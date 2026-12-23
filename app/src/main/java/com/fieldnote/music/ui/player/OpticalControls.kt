package com.fieldnote.music.ui.player

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.voidglass.LocalGlassPulse
import com.fieldnote.music.ui.voidglass.OpticalProgress

internal val hudWhite = Color(0xFFF2F6FA)
internal val hudMuted = Color(0xFFC3D5E7)
internal val hudBlue = Color(0xFF67CEFF)
internal val hudOrange = Color(0xFFFF8B56)

/** An unbounded shadow only behind the reading area. It never samples the text. */
internal fun Modifier.opticalShade(strength: Float = .78f) = drawWithCache {
    val rx = size.width.coerceAtLeast(1f)
    val ry = (size.height * .96f).coerceAtLeast(76.dp.toPx())
    val ink = Color(0xFF030508)
    val shade = Brush.radialGradient(
        0f to ink.copy(alpha = strength), .58f to ink.copy(alpha = strength * .80f),
        1f to ink.copy(alpha = 0f), center = Offset(size.width * .5f, size.height * .5f), radius = rx
    )
    onDrawBehind {
        scale(1f, ry / rx, center) { drawCircle(shade, rx) }
    }
}

/**
 * Only the ambient glass belongs to the GL surface. Removing all controls in CLEAN also
 * removes their focus, hit regions and accessibility nodes, even during a track change.
 */
@Composable
internal fun OpticalHud(
    clean: Boolean,
    onRestore: () -> Unit,
    onEmpty: () -> Unit,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    val pulse = LocalGlassPulse.current
    DisposableEffect(pulse, clean) {
        pulse.clean = clean
        onDispose { pulse.clean = false }
    }
    BackHandler(clean, onBack = onRestore)
    if (clean) {
        Box(
            Modifier.fillMaxSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                role = Role.Button, onClickLabel = "恢复播放界面", onClick = onRestore
            ).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text("HUD", color = hudWhite, fontFamily = MonoFont, fontSize = 11.sp, letterSpacing = 1.7.sp,
                modifier = Modifier.align(Alignment.TopEnd).opticalShade().padding(vertical = 12.dp))
        }
        return
    }
    val onBlank by rememberUpdatedState(onEmpty)
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            // A descendant (seek bar, lyric list or button) consumes its own gestures first.
            detectTapGestures { onBlank() }
        }.windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter, content = content
    )
}

/** No ripple, travel or scaling of the label. Only the one-pixel underline animates. */
@Composable
internal fun HudKey(
    label: String, action: () -> Unit, modifier: Modifier = Modifier,
    text: String? = null, glyph: ImageVector? = null, tint: Color = hudMuted,
    active: Boolean = false, mono: Boolean = true, enabled: Boolean = true
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val extent = animateFloatAsState(
        if (pressed || focused || hovered || active) 1f else 0f,
        tween(FieldnoteColors.MotionMs), label = "optical underline"
    )
    val view = LocalView.current
    Row(
        modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, interactionSource = interactions, indication = null, role = Role.Button) {
                if (FieldnoteColors.HapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                action()
            }
            .drawWithCache {
                val brush = Brush.horizontalGradient(listOf(Color(0xFF1EA8FF), Color(0xFFFF5A14)))
                onDrawBehind {
                    if (extent.value > 0f) {
                        val half = size.width * .36f * extent.value
                        val y = size.height - 8.dp.toPx()
                        drawLine(brush, Offset(center.x - half, y), Offset(center.x + half, y), 1f)
                    }
                }
            },
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (glyph != null) Icon(glyph, null, Modifier.size(if (text == null) 21.dp else 16.dp), tint = tint)
        if (text != null) Text(
            text, color = tint, fontSize = if (mono) 12.sp else 13.sp,
            fontFamily = if (mono) MonoFont else SansFont, letterSpacing = if (mono) 1.25.sp else .3.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

internal enum class OpticalAction(val description: String) {
    WAIT("加载中"), RETRY("重试"), PAUSE("暂停"), PLAY("播放")
}

internal val PlaybackUiState.opticalAction get() = when {
    isLoading -> OpticalAction.WAIT
    errorMessage != null -> OpticalAction.RETRY
    isPlaying -> OpticalAction.PAUSE
    else -> OpticalAction.PLAY
}

@Composable
internal fun HudTransport(
    state: PlaybackUiState,
    onSeekTo: (Long) -> Unit,
    onCycleLoop: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onEndKey: () -> Unit,
    desk: Boolean = false
) {
    val duration = state.durationMs.coerceAtLeast(0L)
    // A new occurrence of the same track must not inherit a previous drag or seek preview.
    key(state.order.current?.id) {
        var scrub by remember { mutableStateOf<Float?>(null) }
        val elapsed = scrub?.let { deskSeek(duration, it) } ?: state.positionMs.coerceAtLeast(0L)
        val fraction = if (duration > 0) (elapsed.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val position = formatMillis(elapsed)
        val length = formatMillis(duration)
        OpticalProgress(
            fraction = fraction,
            onSeek = { deskSeek(duration, it)?.let(onSeekTo) },
            modifier = Modifier.fillMaxWidth().semantics { stateDescription = "$position / $length" },
            onScrub = { scrub = it }, enabled = state.canSeek && duration > 0
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(position, fontFamily = MonoFont, color = if (scrub != null) hudBlue else hudMuted,
                fontSize = 11.sp, letterSpacing = .9.sp)
            Text(length, fontFamily = MonoFont, color = hudMuted, fontSize = 11.sp, letterSpacing = .9.sp)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val loop = when (state.loopMode) {
            LoopMode.LIST -> Icons.Rounded.Repeat
            LoopMode.SINGLE -> Icons.Rounded.RepeatOne
            LoopMode.SHUFFLE -> Icons.Rounded.Shuffle
        }
        HudKey(state.loopMode.label, onCycleLoop, glyph = loop, tint = hudWhite)
        HudKey("上一首", onPrevious, Modifier.weight(1f), text = "PREV")
        val play = state.opticalAction
        HudKey(play.description, onTogglePlayPause, Modifier.weight(1.19f),
            text = play.name, tint = hudWhite, active = !state.isLoading, enabled = !state.isLoading)
        HudKey("下一首", onNext, Modifier.weight(1f), text = "NEXT")
        HudKey(if (desk) "播放目录" else "快进 15 秒", onEndKey,
            Modifier.weight(1.09f), text = if (desk) "QUEUE" else "+15 S", enabled = desk || state.canSeek)
    }
}

@Composable
internal fun HudIndex(state: PlaybackUiState, showQuality: Boolean) {
    val track = state.currentTrack
    val slot = (state.currentIndex + 1).toString().padStart(2, '0')
    val count = state.entries.size.toString().padStart(2, '0')
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$slot / $count", color = hudBlue, fontFamily = MonoFont, fontSize = 11.sp, letterSpacing = 1.25.sp)
        if (track != null) {
            val source = track.source.tag
            val quality = track.qualityTag.uppercase().removePrefix("$source ").takeUnless { it == source }
            val suffix = if (showQuality && !quality.isNullOrBlank()) "    $quality" else ""
            Text("   //   $source$suffix",
                fontFamily = MonoFont, fontSize = 11.sp, color = hudMuted, letterSpacing = 1.2.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
