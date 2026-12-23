package com.fieldnote.music.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.data.source.LyricLine
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.voidglass.LocalGlassPulse

@Composable
internal fun VoidPlayer(
    state: PlaybackUiState, track: Track, lyrics: Boolean, active: Int, favorite: Boolean,
    onToggleLyrics: () -> Unit, onBack: () -> Unit,
    onTogglePlayPause: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onCycleLoop: () -> Unit, onOpenQueue: () -> Unit, onSeekTo: (Long) -> Unit,
    onFastForward15s: () -> Unit, onOpenDeskMode: () -> Unit,
    onToggleFavorite: () -> Unit, onOpenArtist: () -> Unit
) {
    var clean by rememberSaveable { mutableStateOf(false) }
    val pulse = LocalGlassPulse.current
    val menu = LocalTrackMenu.current
    BackHandler(enabled = lyrics && !clean, onBack = onToggleLyrics)
    OpticalHud(clean, onRestore = { clean = false }, onEmpty = { pulse.triggerPulse(.9f) }) {
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight
        val compact = maxWidth < 360.dp || maxHeight < 610.dp
        val fontScale = LocalDensity.current.fontScale
        val h = maxHeight
        val edge = if (compact) 15.dp else 24.dp
        val controls: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().opticalShade().padding(bottom = 9.dp)) {
                HudIndex(state, showQuality = true)
                val size = when {
                    lyrics -> 27
                    compact || track.title.length > 16 -> 30
                    track.title.length > 10 -> 34
                    else -> 38
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(track.title.uppercase(), modifier = Modifier.weight(1f), color = hudWhite,
                        fontFamily = SansFont, fontSize = size.sp, fontWeight = FontWeight.Bold,
                        lineHeight = (size + 3).sp, letterSpacing = (-1).sp,
                        maxLines = if (lyrics || compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                    HudKey(if (favorite) "取消收藏" else "收藏", onToggleFavorite,
                        glyph = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        tint = if (favorite) hudOrange else hudWhite)
                    HudKey("更多操作，${track.title}", { menu(track) }, glyph = Icons.Rounded.MoreVert,
                        tint = hudWhite)
                }
                Row(
                    Modifier.heightIn(min = 48.dp).clickable(
                        indication = null, interactionSource = remember { MutableInteractionSource() },
                        role = Role.Button, onClickLabel = "打开歌手详情", onClick = onOpenArtist
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(track.artist.ifBlank { "查找歌手" }, color = hudMuted,
                        modifier = Modifier.weight(1f, fill = false), fontSize = 15.sp,
                        fontFamily = SansFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = hudMuted)
                }
                HudTransport(state, onSeekTo, onCycleLoop, onPrevious, onTogglePlayPause, onNext, onFastForward15s)
                Row(Modifier.fillMaxWidth().padding(top = if (compact) 0.dp else 9.dp)) {
                    val showGlyph = !compact && fontScale <= 1.25f
                    HudKey(if (lyrics) "看封面" else "同步歌词", onToggleLyrics, Modifier.weight(.8f),
                        text = if (lyrics) "封面" else "歌词", mono = false,
                        glyph = if (showGlyph) Icons.Rounded.Lyrics else null,
                        tint = if (lyrics) hudBlue else hudMuted)
                    HudKey("桌搭模式", onOpenDeskMode, Modifier.weight(1.1f), text = "桌搭模式", mono = false,
                        glyph = if (showGlyph) Icons.Rounded.DesktopWindows else null)
                    HudKey("播放目录，共 ${state.entries.size} 首", onOpenQueue, Modifier.weight(1.1f),
                        text = "目录 (${state.entries.size})", mono = false,
                        glyph = if (showGlyph) Icons.AutoMirrored.Rounded.QueueMusic else null)
                }
            }
        }
        val stage: @Composable (Modifier) -> Unit = { modifier ->
            if (lyrics) HudLyrics(
                state.lyrics, active, onSeekTo, onToggleLyrics, modifier.fillMaxWidth().opticalShade()
            ) else Spacer(modifier)
        }
        if (wide) {
            Row(Modifier.widthIn(max = 1080.dp).fillMaxSize().padding(horizontal = edge),
                horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    HudPlayerHeader(onBack, onClean = { clean = true })
                    stage(Modifier.weight(1f))
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                    .heightIn(min = h), verticalArrangement = Arrangement.Bottom) { controls() }
            }
        } else {
            // The scroll fallback has a bounded lyric viewport, even in a tiny split window.
            val scroll = h < 568.dp || fontScale > 1.3f
            val layout = Modifier.widthIn(max = 548.dp).fillMaxSize().padding(horizontal = edge)
            Column(
                if (scroll) layout.verticalScroll(rememberScrollState()).heightIn(min = h) else layout,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                HudPlayerHeader(onBack, onClean = { clean = true })
                stage(if (!scroll) Modifier.weight(1f)
                    else Modifier.height(if (lyrics) 196.dp else 64.dp))
                controls()
            }
        }
    }
}

@Composable
private fun HudPlayerHeader(back: () -> Unit, onClean: () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().opticalShade().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        HudKey("收起播放器", back, glyph = Icons.Rounded.KeyboardArrowDown, tint = hudWhite)
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.heightIn(min = 48.dp).clickable(
                    indication = null, interactionSource = remember { MutableInteractionSource() },
                    role = Role.Button, onClickLabel = "切换界面框架"
                ) { choosing = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(16.dp, 17.dp)) {
                    val step = size.width / 5
                    listOf(.4f, .85f, 1f, .65f, .35f).forEachIndexed { i, mark ->
                        val x = (i + .5f) * step
                        drawLine(hudBlue, Offset(x, center.y * (1 - mark)),
                            Offset(x, center.y * (1 + mark)), step * .5f)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text("VOID SHARDS", fontFamily = MonoFont, fontSize = 11.sp, letterSpacing = 1.5.sp,
                    color = hudWhite, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(14.dp), tint = hudMuted)
            }
            PlayerFrameworkMenu(choosing) { choosing = false }
        }
        HudKey("进入纯净模式", onClean, text = "CLEAN", tint = hudWhite)
    }
}

@Composable
private fun HudLyrics(
    lines: List<LyricLine>, active: Int, seek: (Long) -> Unit,
    close: () -> Unit, modifier: Modifier
) {
    if (lines.isEmpty()) {
        Box(modifier.clickable(role = Role.Button, onClickLabel = "返回封面", onClick = close),
            contentAlignment = Alignment.Center) {
            Text("暂无同步歌词  /  轻触返回", fontFamily = SansFont, color = hudMuted)
        }
        return
    }
    val scroll = rememberLazyListState()
    val reduced = FieldnoteColors.ReduceMotion
    LaunchedEffect(lines, active, reduced) {
        // Anchor the current verse itself. Previous lines can wrap to several rows.
        val target = active.coerceIn(0, lines.lastIndex)
        val offset = -scroll.layoutInfo.viewportSize.height / 4
        if (reduced || active < 1) scroll.scrollToItem(target, offset)
        else scroll.animateScrollToItem(target, offset)
    }
    LazyColumn(state = scroll, modifier = modifier,
        contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.Center) {
        itemsIndexed(lines) { i, line ->
            val current = active == i
            val marker = if (current) Modifier.drawBehind {
                drawLine(hudOrange, Offset(0f, 10.dp.toPx()),
                    Offset(0f, size.height - 10.dp.toPx()), 4.dp.toPx())
            }.padding(start = 15.dp) else Modifier
            Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClickLabel = "跳转到这句") { seek(line.timeMs) }
                .then(marker).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                Text(line.text, fontFamily = SansFont, fontSize = if (current) 22.sp else 16.sp,
                    color = if (current) hudWhite else hudMuted,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                    lineHeight = if (current) 30.sp else 24.sp, letterSpacing = .6.sp)
            }
        }
    }
}
