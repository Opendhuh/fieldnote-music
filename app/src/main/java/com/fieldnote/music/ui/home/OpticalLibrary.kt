package com.fieldnote.music.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.prefs.UiFramework
import com.fieldnote.music.core.theme.FieldnoteColors as C
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.player.TrackMenuIcon
import com.fieldnote.music.ui.player.opticalAction
import com.fieldnote.music.ui.voidglass.OpticalProgress
import kotlin.math.sin

internal val opticalLibrary get() = C.Framework == UiFramework.VOID_SHARDS
private val prismLine = Brush.horizontalGradient(listOf(Color(0xFF1EA8FF), Color(0xFFADE6FF), Color(0xFFFF5A14)))

/** The wide gap above the readout exposes the shared scene. No second player or clock. */
@Composable
internal fun OpticalDeck(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenQueue: () -> Unit
) {
    val track = state.currentTrack
    val enabled = track != null || state.queue.isNotEmpty()
    val status = when {
        state.isLoading -> "LOADING"
        state.errorMessage != null -> "PLAYBACK ERROR"
        track == null -> "STANDBY"
        state.isPlaying -> "NOW PLAYING"
        else -> "PAUSED"
    }
    val visibleHeight = LocalConfiguration.current.screenHeightDp
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().homeAction(
                label = if (track == null) "搜索歌曲或歌手" else "打开播放器", onClick = onOpen
            ).padding(top = (visibleHeight * .35f - 184f).coerceIn(26f, 140f).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    status + (track?.let { "   /   ${it.source.tag}" } ?: ""),
                    color = C.AccentInk, fontFamily = MonoFont, fontSize = 10.sp, letterSpacing = 1.5.sp
                )
                Text(
                    track?.title ?: "选择曲目", color = C.TextPrimary, fontSize = 29.sp,
                    lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.65).sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    track?.artist ?: "FIELDNOTE  /  MK-I", color = C.TextSecondary, fontSize = 13.sp,
                    lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (state.lyrics.isNotEmpty()) {
                    Text(state.currentLyricLine()?.text.orEmpty(), color = C.TextSecondary,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.Rounded.NorthEast, null, Modifier.size(21.dp), tint = C.TextPrimary)
        }
        val duration = state.durationMs.coerceAtLeast(0L)
        var scrub by remember(track?.id) { mutableStateOf<Float?>(null) }
        val fraction = if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            if (duration > 0L && state.canSeek) {
                OpticalProgress(
                    fraction, { onSeekTo((it * duration).toLong().coerceIn(0L, duration)) },
                    Modifier.fillMaxWidth(), onScrub = { scrub = it }
                )
            } else {
                HorizontalDivider(Modifier.padding(top = 21.dp), color = C.BorderHairline)
            }
            val position = scrub?.let { (duration * it).toLong() } ?: state.positionMs
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (ms in listOf(position, duration)) {
                    Text(formatMillis(ms), color = C.TextSecondary, fontFamily = MonoFont, fontSize = 10.sp,
                        lineHeight = 14.sp, letterSpacing = 1.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OpticalKey("PREV", "上一首", enabled, false, onPrevious)
            OpticalKey(state.opticalAction.name, state.opticalAction.description, enabled && !state.isLoading, true, onToggle)
            OpticalKey("NEXT", "下一首", enabled, false, onNext)
            Spacer(Modifier.weight(1f))
            if (track != null) TrackMenuIcon(track, C.TextPrimary)
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, "播放目录",
                Modifier.size(48.dp).homeAction(onClick = onOpenQueue).padding(12.dp), tint = C.TextPrimary)
        }
    }
}

@Composable
private fun RowScope.OpticalKey(
    label: String, description: String, enabled: Boolean, primary: Boolean, onClick: () -> Unit
) {
    Box(
        Modifier.weight(1.6f).heightIn(min = 48.dp).homeAction(enabled, description, onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontFamily = MonoFont, fontSize = 11.sp, letterSpacing = 1.sp, maxLines = 1,
            color = when {
                !enabled -> C.TextTertiary
                primary -> C.TextPrimary
                else -> C.TextSecondary
            },
            modifier = Modifier.drawBehind {
                if (primary && enabled) drawLine(
                    prismLine, Offset(0f, size.height + 4.dp.toPx()), Offset(size.width, size.height + 4.dp.toPx()), 1f
                )
            }
        )
    }
}

@Composable
internal fun OpticalRecommendations(
    date: String, dailyCount: Int?, dailyLoading: Boolean, pulseCount: Int?, pulseLoading: Boolean,
    onDaily: () -> Unit, onPulse: () -> Unit
) {
    val rule = C.BorderHairline
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Max).drawBehind {
            drawLine(rule, Offset.Zero, Offset(size.width, 0f), 1f)
            drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1f)
            drawLine(rule, Offset(center.x, 13.dp.toPx()), Offset(center.x, size.height - 13.dp.toPx()), 1f)
        }
    ) {
        for (daily in listOf(true, false)) {
            val accent = if (daily) Color(0xFF67CEFF) else Color(0xFFFF8B56)
            val loading = if (daily) dailyLoading else pulseLoading
            val count = if (daily) dailyCount else pulseCount
            val state = when {
                loading -> if (daily) "同步中…" else "生成中…"
                count != null -> "$count 首"
                daily -> "待同步"
                else -> "根据收藏生成"
            }
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .semantics { stateDescription = if (daily) "$date，$state" else state }
                    .homeAction(!loading, onClick = if (daily) onDaily else onPulse)
                    .padding(vertical = 14.dp).padding(start = if (daily) 0.dp else 15.dp, end = if (daily) 15.dp else 0.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (daily) "UR / DAILY" else "UR / PULSE", Modifier.weight(1f), color = accent,
                        fontFamily = MonoFont, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.sp
                    )
                    Icon(Icons.Rounded.NorthEast, null, Modifier.size(15.dp), tint = accent)
                }
                OpticalOrbit(daily, accent, Modifier.fillMaxWidth().height(64.dp))
                Text(if (daily) "网易云日推" else "心动模式", color = C.TextPrimary,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                Text(if (daily) "$date  ·  $state" else state, color = C.TextSecondary, fontFamily = MonoFont,
                    fontSize = 11.sp, lineHeight = 17.sp)
            }
        }
    }
}

/** Mirrors the prototype's two 120 × 80 wire drawings. One cached layer per illustration. */
@Composable
internal fun OpticalOrbit(daily: Boolean, ink: Color, modifier: Modifier) {
    val heart = remember {
        Path().apply {
            moveTo(0f, 32f)
            cubicTo(-14f, 20f, -42f, 4f, -36f, -15f)
            cubicTo(-31f, -32f, -12f, -29f, 0f, -14f)
            cubicTo(14f, -31f, 32f, -29f, 36f, -14f)
            cubicTo(41f, 4f, 12f, 21f, 0f, 32f)
            close()
        }
    }
    Canvas(modifier.graphicsLayer()) {
        val factor = minOf(size.width / 120f, size.height / 80f)
        val stroke = Stroke(.72f)
        translate(center.x - 60f * factor, center.y - 40f * factor) {
            scale(factor, factor, Offset.Zero) {
                repeat(28) { i ->
                    val f = i / 27f
                    if (daily) {
                        val radius = Offset(34f + f * 4f, 13f + f * 7f)
                        rotate(f * 155f - 78f, Offset(60f, 40f)) {
                            drawOval(ink, Offset(60f + 3f * sin(f * 6f), 40f) - radius,
                                Size(radius.x * 2, radius.y * 2), alpha = .45f + f * .5f, style = stroke)
                        }
                    } else {
                        translate(61f + f * 4f, 38f + f * 1.2f) {
                            rotate(2f - f * 22f, Offset.Zero) {
                                scale(.55f + f * .5f, Offset.Zero) {
                                    drawPath(heart, ink, alpha = .45f + f * .52f, style = stroke)
                                }
                            }
                        }
                    }
                }
                if (daily) drawCircle(ink, 4f, Offset(60f, 40f))
                else drawCircle(ink, 1.6f, Offset(64f, 39f))
            }
        }
    }
}
