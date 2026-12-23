package com.fieldnote.music.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun VoidDesk(
    state: PlaybackUiState, appearance: AppearanceConfig, controls: Boolean, fullScreen: Boolean,
    onControls: () -> Unit, onFullscreen: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit,
    onTogglePlayPause: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onCycleLoop: () -> Unit, onOpenQueue: () -> Unit, onSeekTo: (Long) -> Unit
) {
    var clean by rememberSaveable { mutableStateOf(false) }
    OpticalHud(clean, onRestore = { clean = false }, onEmpty = onControls) {
        val h = maxHeight
        val wide = deskWide(maxWidth.value, h.value) && maxWidth >= 580.dp
        val compact = h < 520.dp || maxWidth < 355.dp
        val edge = (maxWidth * .05f).coerceIn(12.dp, 75.dp)
        val header = 56.dp
        val footer = if (compact) 5.dp else 22.dp
        // Hiding the controls leaves the clock, track and lyric in exactly the same places.
        val keys: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth().heightIn(min = 90.dp + with(LocalDensity.current) { 24.sp.toDp() })) {
                if (controls && state.currentTrack == null && state.entries.isEmpty()) {
                    Box(Modifier.matchParentSize().opticalShade(), contentAlignment = Alignment.Center) {
                        HudKey("打开播放目录选歌", onOpenQueue, text = "选歌  /  QUEUE", tint = hudBlue)
                    }
                } else if (controls) Column(Modifier.fillMaxWidth().opticalShade()) {
                    HudTransport(state, onSeekTo, onCycleLoop, onPrevious, onTogglePlayPause, onNext,
                        onOpenQueue, desk = true)
                }
            }
        }
        val clock: @Composable () -> Unit = {
            if (appearance.voidDeskClock) HudClock(appearance.voidDeskSeconds, wide, compact)
        }
        val lyric: @Composable () -> Unit = {
            if (appearance.voidDeskLyrics) {
                val verse = deskVerses(state.lyrics, state.positionMs)
                Text(
                    verse.first.ifBlank { if (verse.second.isNotBlank()) "♪" else "暂无同步歌词" },
                    modifier = Modifier.fillMaxWidth().opticalShade(.70f),
                    textAlign = if (wide) TextAlign.End else TextAlign.Start,
                    fontFamily = SansFont, fontSize = if (compact) 16.sp else 19.sp,
                    lineHeight = 26.sp, letterSpacing = 1.3.sp, color = hudWhite,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Column(Modifier.widthIn(max = 1520.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .heightIn(min = h).padding(horizontal = edge, vertical = 0.dp)) {
            Box(Modifier.fillMaxWidth().height(header)) {
                if (controls) Row(
                    Modifier.fillMaxSize().opticalShade(), verticalAlignment = Alignment.CenterVertically
                ) {
                    HudKey("退出桌搭", onExit, glyph = Icons.AutoMirrored.Rounded.ArrowBack, tint = hudWhite)
                    Text(if (compact && !wide) "DESK" else "FIELDNOTE  /  DESK",
                        modifier = Modifier.weight(1f), color = hudMuted, fontFamily = MonoFont,
                        fontSize = 11.sp, letterSpacing = 1.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    HudKey("进入纯净模式", { clean = true }, text = "CLEAN", tint = hudWhite)
                    HudKey(if (fullScreen) "退出全屏" else "进入全屏", onFullscreen,
                        glyph = if (fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen)
                    HudKey("桌搭设置", onSettings, glyph = Icons.Rounded.Settings)
                }
            }
            if (wide) {
                val body = (h - header - footer).coerceAtLeast(0.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(edge)) {
                    Column(Modifier.weight(1f).heightIn(min = body), verticalArrangement = Arrangement.Bottom) {
                        HudDeskTrack(state, controls, compact)
                        Spacer(Modifier.height(if (compact) 4.dp else 18.dp))
                        keys()
                    }
                    Column(Modifier.weight(1f).heightIn(min = body),
                        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
                        clock()
                        Spacer(Modifier.height(if (compact) 12.dp else 35.dp))
                        lyric()
                    }
                }
            } else {
                Column(Modifier.widthIn(max = 630.dp).fillMaxWidth()
                    .heightIn(min = (h - header - footer).coerceAtLeast(0.dp))
                    .align(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.SpaceBetween) {
                    Box(Modifier.padding(top = (h * .06f).coerceAtMost(68.dp))) { clock() }
                    Column(Modifier.padding(top = 22.dp)) {
                        HudDeskTrack(state, controls, compact)
                        Spacer(Modifier.height(16.dp))
                        lyric()
                        Spacer(Modifier.height(22.dp))
                        keys()
                    }
                }
            }
            Spacer(Modifier.height(footer))
        }
    }
}

@Composable
private fun HudDeskTrack(state: PlaybackUiState, controls: Boolean, compact: Boolean) {
    val track = state.currentTrack
    val menu = LocalTrackMenu.current
    Column(Modifier.fillMaxWidth().opticalShade()) {
        HudIndex(state, showQuality = false)
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(track?.title?.uppercase() ?: "待机中", modifier = Modifier.weight(1f),
                fontFamily = SansFont, fontWeight = FontWeight.Bold, fontSize = if (compact) 26.sp else 36.sp,
                lineHeight = if (compact) 30.sp else 39.sp, color = hudWhite,
                letterSpacing = (-1).sp, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(48.dp)) {
                if (controls && track != null) HudKey("更多操作，${track.title}", { menu(track) },
                    glyph = Icons.Rounded.MoreVert, tint = hudWhite)
            }
        }
        if (track != null) Text(track.artist, fontFamily = SansFont, fontSize = 15.sp, color = hudMuted,
            letterSpacing = .6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val hudDate = DateTimeFormatter.ofPattern("MM.dd  EEE", Locale.US)

@Composable
private fun HudClock(seconds: Boolean, wide: Boolean, compact: Boolean) {
    val owner = LocalLifecycleOwner.current
    val now by produceState(remember { LocalDateTime.now() }, owner, seconds) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val tick = LocalDateTime.now()
                value = tick
                val remaining = if (seconds) 1 else 60 - tick.second
                delay(remaining * 1_000L - tick.nano / 1_000_000)
            }
        }
    }
    val stamp = deskTime(now).stamp
    Column(Modifier.fillMaxWidth().opticalShade(), horizontalAlignment = if (wide) Alignment.End else Alignment.Start) {
        Text(now.format(hudDate).uppercase(), color = hudBlue, fontFamily = MonoFont, fontSize = 11.sp,
            letterSpacing = 1.5.sp)
        BoxWithConstraints {
            val limit = if (compact) 54f else 90f
            val font = with(LocalDensity.current) { (maxWidth / (if (seconds) 4.55f else 2.92f)).toSp() }
            val size = minOf(limit, font.value).sp
            Text(if (seconds) stamp else stamp.take(5), color = hudWhite, fontFamily = SansFont,
                fontSize = size, letterSpacing = (-1.5).sp, lineHeight = size * 1.08f, maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}
