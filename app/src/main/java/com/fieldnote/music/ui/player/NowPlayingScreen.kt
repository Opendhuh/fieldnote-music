package com.fieldnote.music.ui.player

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.prefs.UiFramework
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.lyricPatternBackground
import com.fieldnote.music.core.ui.WaveformBar
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(
    state: PlaybackUiState,
    appearance: AppearanceConfig = AppearanceConfig(),
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleLoop: () -> Unit,
    onOpenQueue: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onFastForward15s: () -> Unit,
    onOpenDeskMode: () -> Unit,
    favoriteTrackIds: Set<String>,
    onToggleFavorite: (Track) -> Unit,
    onOpenArtist: (Track) -> Unit,
    initialLyrics: Boolean = false
) {
    val track = state.currentTrack ?: return
    var lyrics by rememberSaveable { mutableStateOf(initialLyrics) }
    var direction by remember { mutableIntStateOf(1) }
    val toggle = { lyrics = !lyrics }
    val active = remember(state.lyrics, state.positionMs) {
        state.lyrics.indexOfLast { it.timeMs <= state.positionMs + 300L }
    }
    if (appearance.framework == UiFramework.VOID_SHARDS) {
        VoidPlayer(
            state = state, track = track, lyrics = lyrics, active = active,
            favorite = track.id in favoriteTrackIds,
            onToggleLyrics = toggle, onBack = onBack,
            onTogglePlayPause = onTogglePlayPause, onPrevious = onPrevious, onNext = onNext,
            onCycleLoop = onCycleLoop, onOpenQueue = onOpenQueue,
            onSeekTo = onSeekTo, onFastForward15s = onFastForward15s,
            onOpenDeskMode = onOpenDeskMode, onToggleFavorite = { onToggleFavorite(track) },
            onOpenArtist = { onOpenArtist(track) }
        )
        return
    }
    var scrubbing by remember(track.id) { mutableStateOf<Float?>(null) }
    val progress = scrubbing ?: if (state.durationMs > 0)
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    val canvas = Colors.OriginalCanvasBase.copy(alpha = if (Colors.hasCustomBg) .68f else 1f)

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(canvas).systemBarsPadding().displayCutoutPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val wide = maxWidth >= 615.dp && maxWidth > maxHeight
        val compact = maxWidth < 355.dp || maxHeight < 660.dp
        val w = if (wide) minOf(maxWidth * .46f, 490.dp) else minOf(maxWidth, 526.dp)
        val h = maxHeight
        val edge = if (compact) 12.dp else 18.dp
        val side = minOf(w - edge * 2, (h - if (wide) 70.dp else 410.dp).coerceAtLeast(208.dp)).coerceAtLeast(1.dp)
        val art: @Composable () -> Unit = {
            PlayerHeader(track, state.isPlaying, onBack, onOpenQueue)
            Box(
                Modifier.size(side).clipToBounds().clickable(
                    role = Role.Button, onClickLabel = if (lyrics) "看封面" else "看歌词", onClick = toggle
                )
            ) {
                Crossfade(lyrics, animationSpec = tween(if (Colors.ReduceMotion) 0 else 200), label = "lyrics") { show ->
                    when {
                        show -> Lyrics(state, active, appearance, onSeekTo)
                        else -> MovingArtwork(track, appearance, state.isPlaying, progress, state.currentIndex, direction)
                    }
                }
            }
        }
        val controls: @Composable () -> Unit = {
            SongInfo(track, track.id in favoriteTrackIds, state.lyrics.getOrNull(active)?.text,
                lyrics, compact, { onOpenArtist(track) }, { onToggleFavorite(track) }, toggle)
            PlayerTime(state, track, progress, appearance, onSeekTo, scrubbing != null) { scrubbing = it }
            TransportKeys(state, onTogglePlayPause,
                onPrevious = { direction = -1; onPrevious() },
                onNext = { direction = 1; onNext() },
                onCycleLoop, onOpenQueue)
            ShortcutKeys(lyrics, state.queue.size, compact, toggle, onOpenDeskMode, onFastForward15s, onOpenQueue)
        }
        val layout = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).heightIn(min = h)
            .padding(horizontal = edge, vertical = 6.dp)
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center) {
                Column(Modifier.width(w).then(layout), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) { art() }
                Column(Modifier.widthIn(max = 520.dp).weight(1f).fillMaxHeight()
                    .verticalScroll(rememberScrollState()).heightIn(min = h)
                    .padding(horizontal = edge, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceEvenly) { controls() }
            }
        } else {
            Column(Modifier.width(w).then(layout), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween) {
                art()
                controls()
            }
        }
    }
}

@Composable
private fun MovingArtwork(
    track: Track, appearance: AppearanceConfig, playing: Boolean,
    progress: Float, index: Int, direction: Int
) {
    val id = appearance.framework.id
    val reduce = Colors.ReduceMotion
    val ms = when {
        reduce -> 0
        id == "brutal" -> 105
        id == "scope" || id == "alloy" -> 255
        id == "neu" -> 280
        id == "graphite" -> 300
        else -> 360
    }
    AnimatedContent(targetState = track, contentKey = { it.id }, label = "record",
        transitionSpec = {
            val entry = when (id) {
                "construct" -> slideIn(tween(ms)) { IntOffset(direction * it.width * 2 / 3, -direction * it.height / 4) }
                "alloy", "scope" -> slideInVertically(tween(ms)) { -it / 5 }
                "dark", "ice", "future" -> scaleIn(tween(ms), initialScale = .79f)
                "paper" -> slideIn(tween(ms)) { IntOffset(direction * it.width / 4, it.height / 14) }
                "brutal" -> slideIn(tween(ms, easing = Easing { (it * 3).toInt() / 3f })) { IntOffset(-16, -16) }
                "graphite" -> EnterTransition.None
                else -> scaleIn(tween(ms), initialScale = .93f) + slideInVertically(tween(ms)) { it / 18 }
            }
            val exit = when (id) {
                "construct" -> slideOut(tween(ms)) { IntOffset(-direction * it.width, direction * it.height / 3) }
                "alloy", "scope" -> slideOutVertically(tween(ms)) { it / 4 }
                "dark", "ice", "future" -> scaleOut(tween(ms), targetScale = 1.12f)
                else -> ExitTransition.None
            }
            (entry + fadeIn(tween(if (id == "graphite") 0 else ms))) togetherWith
                (exit + fadeOut(tween(ms * 3 / 4)))
        }) { item ->
        val entrance = remember(item.id) { Animatable(if (reduce) 1f else 0f) }
        LaunchedEffect(item.id, ms) { entrance.animateTo(1f, tween(ms)) }
        val stage = when (id) {
            "graphite" -> Modifier.drawWithContent {
                val hidden = size.width * (1f - entrance.value)
                clipRect(left = if (direction > 0) hidden else 0f,
                    right = if (direction > 0) size.width else size.width - hidden) {
                    this@drawWithContent.drawContent()
                }
            }
            "paper", "dark", "ice", "future" -> Modifier.graphicsLayer {
                rotationZ = (1f - entrance.value) * direction * if (id == "paper") 12f else 26f
            }
            else -> Modifier
        }
        PlayerArtwork(item, appearance, playing, progress, index + 1, Modifier.fillMaxSize().then(stage))
    }
}

@Composable
private fun Lyrics(state: PlaybackUiState, active: Int, appearance: AppearanceConfig, seek: (Long) -> Unit) {
    val scroll = rememberLazyListState()
    val reduced = Colors.ReduceMotion
    LaunchedEffect(active, state.currentTrack?.id, reduced) {
        val target = (active - 2).coerceAtLeast(0)
        if (reduced || active < 1) scroll.scrollToItem(target) else scroll.animateScrollToItem(target)
    }
    Box(Modifier.fillMaxSize().playingFrame(appearance, state.isPlaying)
        .clip(RoundedCornerShape(appearance.framework.radius.dp))
        .background(Colors.SurfaceRaised).lyricPatternBackground(appearance.lyricBgStyle),
        contentAlignment = Alignment.Center) {
        if (state.lyrics.isEmpty()) {
            Text("暂无同步歌词\n轻触返回封面", textAlign = TextAlign.Center, color = Colors.TextSecondary)
        } else {
            LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 16.dp)) {
                itemsIndexed(state.lyrics) { i, line ->
                    val current = i == active
                    val tint by animateColorAsState(if (current) Colors.AccentInk else Colors.TextSecondary,
                        tween(if (reduced) 0 else 180), label = "lyric ink")
                    Text(line.text, color = tint, textAlign = TextAlign.Center,
                        fontSize = if (current) 19.sp else 15.sp, lineHeight = 24.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(onClickLabel = "跳转到这句") { seek(line.timeMs) }
                            .padding(vertical = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun SongInfo(
    track: Track, favorite: Boolean, line: String?, lyrics: Boolean, compact: Boolean,
    artist: () -> Unit, like: () -> Unit, toggle: () -> Unit
) {
    val id = Colors.FrameworkId
    val accent = Colors.AccentInk
    val centered = id == "dark" || id == "neu"
    val bold = id == "brutal" || id == "construct"
    val title = if (compact) 24 else if (bold) 34 else 29
    val edge = if (id == "construct") Modifier.drawBehind {
        drawRect(Colors.AccentLime, size = size.copy(width = 10.dp.toPx()))
    }.padding(start = 20.dp) else Modifier
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).then(edge)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (centered) FavoriteKey(track.id, favorite, like)
            Column(Modifier.weight(1f),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
                AnimatedContent(track.title, label = "title", transitionSpec = {
                    val ms = if (Colors.ReduceMotion) 0 else 185
                    (slideInHorizontally(tween(ms)) { it / 10 } + fadeIn(tween(ms))) togetherWith fadeOut(tween(ms))
                }) { name ->
                    Text(name, style = MaterialTheme.typography.titleLarge,
                        fontSize = title.sp, lineHeight = (title + 7).sp,
                        fontWeight = if (bold) FontWeight.Black else FontWeight.ExtraBold,
                        color = if (id == "maximal") accent else Colors.TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.heightIn(min = 48.dp).clickable(
                    role = Role.Button, onClickLabel = "打开歌手详情", onClick = artist),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(track.artist.ifBlank { "查找歌手" }, modifier = Modifier.weight(1f, fill = false),
                        fontSize = 16.sp, color = Colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(21.dp), tint = Colors.TextSecondary)
                }
            }
            if (!centered) {
                FavoriteKey(track.id, favorite, like)
                Spacer(Modifier.width(4.dp))
            }
            CurrentTrackMenuKey(track)
        }
        val background = when (id) {
            "brutal" -> Modifier.background(Colors.TextPrimary)
            "scope", "maximal" -> Modifier.background(Colors.SurfaceRaised).border(1.dp, Colors.BorderHairline)
            "paper", "construct" -> Modifier.drawBehind {
                drawLine(Colors.BorderHairline, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            }
            else -> Modifier
        }
        val ink = if (id == "brutal") Colors.OriginalCanvasBase else Colors.TextPrimary
        val text = if (!lyrics && !line.isNullOrBlank()) line else "${track.source.tag}   /   ${track.qualityTag}   ·   ${track.sourceId}"
        Row(Modifier.fillMaxWidth().then(background).heightIn(min = 40.dp)
            .clickable(role = Role.Button, onClickLabel = if (lyrics) "看封面" else "看歌词", onClick = toggle)
            .padding(horizontal = 8.dp), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            if (id == "maximal") Text("✦  ", color = accent)
            else Box(Modifier.size(14.dp, 2.dp).background(if (id == "brutal") ink else accent))
            Spacer(Modifier.width(8.dp))
            Crossfade(text, Modifier.weight(1f, fill = false),
                animationSpec = tween(if (Colors.ReduceMotion) 0 else 165), label = "lyric line") {
                Text(it, color = ink, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (id == "maximal") Text("  ✦", color = accent)
        }
    }
}

@Composable
private fun PlayerTime(
    state: PlaybackUiState, track: Track, progress: Float, appearance: AppearanceConfig,
    seek: (Long) -> Unit, scrubbing: Boolean, previewPosition: (Float?) -> Unit
) {
    var preview by remember(track.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(preview) {
        if (preview != null) {
            delay(650)
            preview = null
        }
    }
    Column(Modifier.fillMaxWidth()) {
        WaveformBar(
            progress = progress, seedKey = track.id, isPlaying = state.isPlaying,
            progressStyle = appearance.progressStyle, followProgress = appearance.followProgress,
            onScrubFraction = previewPosition,
            onSeekFraction = { fraction ->
                if (state.durationMs > 0) {
                    val ms = (state.durationMs * fraction).toLong()
                    preview = ms
                    seek(ms)
                }
            }
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val elapsed = if (scrubbing) (state.durationMs * progress).toLong() else preview ?: state.positionMs
            Text(formatMillis(elapsed), fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                color = if (!scrubbing && preview == null) Colors.TextSecondary else Colors.AccentInk)
            Text(formatMillis(state.durationMs), fontFamily = FontFamily.Monospace,
                fontSize = 13.sp, color = Colors.TextSecondary)
        }
    }
}
