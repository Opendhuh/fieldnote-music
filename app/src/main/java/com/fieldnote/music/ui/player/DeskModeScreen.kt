package com.fieldnote.music.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.prefs.UiFramework
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.readableOn
import com.fieldnote.music.core.ui.AsciiFlowCanvas
import com.fieldnote.music.core.ui.WaveformBar
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.core.ui.rememberAsciiBitmap
import com.fieldnote.music.core.ui.rememberDeskQuiet
import com.fieldnote.music.player.PlaybackUiState
import kotlin.math.sin

private val deskWhite = Color(0xFFF7FAF7)
private val deskMist = Color(0xFFCCD8D4)
private val deskDark = Color(0xFF070E0F)

@Composable
fun DeskModeScreen(
    state: PlaybackUiState,
    appearance: AppearanceConfig,
    onExit: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleLoop: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onOpenAscii: (() -> Unit)? = null
) {
    val app = LocalContext.current.applicationContext as FieldnoteApp
    var settings by rememberSaveable { mutableStateOf(false) }
    var controls by rememberSaveable { mutableStateOf(true) }
    var fullScreen by rememberSaveable { mutableStateOf(true) }
    var stayAwake by rememberSaveable { mutableStateOf(true) }
    var orientation by rememberSaveable { mutableStateOf(DeskOrientation.SYSTEM) }
    val framework = FieldnoteColors.FrameworkId
    val reduced = rememberDeskQuiet(FieldnoteColors.ReduceMotion, settings)
    val signal = FieldnoteColors.AccentLime
    // The surface stays dark even when the user selects a pale framework.
    val accent = remember(signal) { readableOn(signal, Color(0xFF202729)) }

    DeskWindow(fullScreen, stayAwake, orientation)
    BackHandler { if (settings) settings = false else onExit() }
    if (settings) {
        DeskSettings(
            appearance = appearance, store = app.appearanceStore, accent = accent,
            orientation = orientation, stayAwake = stayAwake,
            onOrientation = { settings = false; orientation = it },
            onWake = { stayAwake = !stayAwake }, onClose = { settings = false },
            onOpenSettings = onOpenSettings?.let { open -> { onExit(); open() } },
            onOpenAscii = onOpenAscii?.let { open -> { onExit(); open() } }
        )
    }

    if (appearance.framework == UiFramework.VOID_SHARDS) {
        VoidDesk(
            state = state, appearance = appearance, controls = controls, fullScreen = fullScreen,
            onControls = { controls = !controls }, onFullscreen = { fullScreen = !fullScreen },
            onSettings = { settings = true }, onExit = onExit,
            onTogglePlayPause = onTogglePlayPause, onPrevious = onPrevious, onNext = onNext,
            onCycleLoop = onCycleLoop, onOpenQueue = onOpenQueue, onSeekTo = onSeekTo
        )
        return
    }

    val image = rememberAsciiBitmap(appearance.asciiImagePath)
    BoxWithConstraints(Modifier.fillMaxSize().background(deskDark)) {
        val wide = deskWide(maxWidth.value, maxHeight.value)
        val veil = remember(wide, image != null) { deskVeil(wide, image != null) }
        AsciiFlowCanvas(
            isPlaying = state.isPlaying, sourceBitmap = image,
            columnsOverride = appearance.asciiColumns, reduceMotion = reduced,
            flowTint = if (appearance.deskTint) accent else null,
            modifier = Modifier.fillMaxSize()
        )
        // A sibling behind the controls keeps a seek gesture from also hiding the UI.
        Box(
            Modifier.fillMaxSize().background(veil).semantics {
                contentDescription = if (controls) "桌搭控件已显示" else "桌搭控件已隐藏"
            }.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = if (controls) "隐藏桌搭控件" else "显示桌搭控件"
            ) { controls = !controls }
        )
        BoxWithConstraints(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = (maxWidth * .055f).coerceIn(14.dp, 88.dp))
        ) {
            val height = maxHeight
            val narrow = maxWidth < 312.dp
            val condensed = height < 620.dp || LocalDensity.current.fontScale > 1.35f
            val tight = height < 345.dp
            val footer = if (tight) 0.dp else 28.dp
            val header = if (tight) 48.dp else 62.dp
            val spacing = if (condensed) 9.dp else (height * .023f).coerceAtMost(24.dp)
            val clockWidth = minOf(675.dp, height * if (wide) 1.02f else .46f)
            val transport = if (condensed) 64.dp else 78.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.height(header).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(7.dp).background(if (state.isPlaying) accent else deskMist, CircleShape))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        if (narrow) "DESK" else "FIELDNOTE  /  DESK",
                        color = deskWhite, fontWeight = FontWeight.Bold, maxLines = 1,
                        fontSize = if (wide) 14.sp else 11.sp, letterSpacing = 1.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    DeskControls(controls, reduced) {
                        Row {
                            DeskKey(Icons.Rounded.Tune, "桌搭设置", accent, plain = true) { settings = true }
                            DeskKey(
                                if (fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                if (fullScreen) "退出全屏" else "进入全屏", accent, plain = true
                            ) { fullScreen = !fullScreen }
                            DeskKey(Icons.Rounded.Close, "退出桌搭", accent, onClick = onExit)
                        }
                    }
                }
                if (wide) {
                    Row(
                        Modifier.fillMaxWidth().weight(1f).padding(bottom = if (tight) 0.dp else height * .12f),
                        horizontalArrangement = Arrangement.spacedBy(30.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            DeskClock(true, clockWidth, spacing, framework)
                            Spacer(Modifier.height(spacing))
                            DeskSong(state, accent, reduced, centered = false, controls = controls)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            DeskLyric(state, framework, reduced, tight)
                            Spacer(Modifier.height(if (tight) 0.dp else spacing))
                            DeskProgress(state, appearance, onSeekTo, reduced, compact = true)
                        }
                    }
                } else {
                    Column(
                        Modifier.weight(1f).widthIn(max = 680.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.weight(.34f))
                        DeskClock(false, clockWidth, spacing, framework)
                        Spacer(Modifier.height(spacing))
                        DeskSong(state, accent, reduced, centered = true, controls = controls)
                        Spacer(Modifier.weight(.20f))
                        DeskLyric(state, framework, reduced, condensed)
                        Spacer(Modifier.weight(.66f))
                    }
                    DeskProgress(state, appearance, onSeekTo, reduced, compact = condensed)
                    Spacer(Modifier.height(if (condensed) 3.dp else 18.dp))
                    Box(Modifier.height(transport), contentAlignment = Alignment.Center) {
                        DeskControls(controls, reduced) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(25.dp)
                            ) {
                                DeskKey(Icons.Rounded.SkipPrevious, "上一首", accent, 51.dp, onClick = onPrevious)
                                DeskKey(
                                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    if (state.isPlaying) "暂停" else "播放", accent,
                                    if (condensed) 58.dp else 66.dp, active = true, onClick = onTogglePlayPause
                                )
                                DeskKey(Icons.Rounded.SkipNext, "下一首", accent, 51.dp, onClick = onNext)
                            }
                        }
                    }
                }
                if (!tight) Box(Modifier.height(footer), contentAlignment = Alignment.Center) {
                    DeskControls(controls, reduced) {
                        Text(
                            if (stayAwake) "轻触空白隐藏控件   ·   屏幕常亮" else "轻触空白隐藏控件",
                            fontSize = 12.sp, color = Color(0xFFB4C3BD), maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskControls(show: Boolean, reduced: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = show,
        enter = fadeIn(tween(if (reduced) 0 else 180)),
        exit = fadeOut(tween(if (reduced) 0 else 150))
    ) { content() }
}

@Composable
internal fun DeskKey(
    glyph: ImageVector,
    label: String,
    accent: Color,
    size: Dp = 48.dp,
    plain: Boolean = false,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val shape = when (FieldnoteColors.FrameworkId) {
        "construct", "brutal" -> RoundedCornerShape(1.dp)
        else -> CircleShape
    }
    val fill = when {
        active -> accent
        plain -> Color.Transparent
        else -> Color(0x78182522)
    }
    Box(
        Modifier.size(size).clip(shape).background(fill)
            .then(if (plain || active) Modifier else Modifier.border(1.dp, Color(0x32DBFFF4), shape))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(glyph, label, tint = if (active) deskDark else deskWhite, modifier = Modifier.size(size * .5f))
    }
}

@Composable
private fun DeskSong(state: PlaybackUiState, accent: Color, reduced: Boolean, centered: Boolean, controls: Boolean) {
    val track = state.currentTrack
    val openMenu = LocalTrackMenu.current
    val tick = if (reduced || !state.isPlaying) 0f else state.positionMs / 123f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Canvas(Modifier.size(if (centered && track != null) 48.dp else 18.dp, 18.dp)) {
            for (i in 0..4) {
                val bar = if (!state.isPlaying) .12f else .24f + .66f * (.5f + .5f * sin(tick + i * 1.7f))
                val x = center.x + (i - 2) * size.height / 5
                val h = size.height * bar / 2
                drawLine(accent, Offset(x, center.y - h), Offset(x, center.y + h), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        if (!centered || track == null) Spacer(Modifier.width(10.dp))
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = deskWhite, fontWeight = FontWeight.Bold)) {
                    append(track?.title ?: "待机中")
                }
                if (!track?.artist.isNullOrBlank()) append("   ·   ${track?.artist}")
            },
            modifier = Modifier.weight(1f, fill = false),
            color = deskMist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp
        )
        if (track != null) {
            // Keep the title and clock still when the desk controls fade out.
            Box(Modifier.size(48.dp)) {
                DeskControls(controls, reduced) {
                    DeskKey(Icons.Rounded.MoreVert, "更多操作，${track.title}", accent, plain = true) {
                        openMenu(track)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskLyric(state: PlaybackUiState, framework: String, reduced: Boolean, compact: Boolean) {
    val verses = deskVerses(state.lyrics, state.positionMs)
    val serif = framework in listOf("paper", "night", "maximal")
    val size = if (compact) 17.sp else 22.sp
    Crossfade(verses, animationSpec = tween(if (reduced) 0 else 220), label = "deskLyric") { lyrics ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                lyrics.first.ifBlank { if (lyrics.second.isBlank()) "暂无同步歌词" else "♪" },
                fontSize = size, lineHeight = size * 1.35f, color = deskWhite,
                style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black, Offset(0f, 2f), 8f)),
                fontFamily = if (serif) FontFamily.Serif else FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis
            )
            if (lyrics.second.isNotBlank()) {
                Spacer(Modifier.height(if (compact) 4.dp else 9.dp))
                Text(
                    lyrics.second, fontSize = if (compact) 13.sp else 16.sp,
                    color = deskMist, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DeskProgress(
    state: PlaybackUiState, appearance: AppearanceConfig, onSeekTo: (Long) -> Unit, reduced: Boolean, compact: Boolean
) {
    val duration = state.durationMs.coerceAtLeast(0L)
    var scrub by remember(state.currentTrack?.id) { mutableStateOf<Float?>(null) }
    val elapsed = scrub?.let { deskSeek(duration, it) } ?: state.positionMs.coerceAtLeast(0L)
    Column(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        WaveformBar(
            progress = if (duration > 0L) (elapsed.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            seedKey = state.currentTrack?.id ?: "desk",
            isPlaying = state.isPlaying && !reduced,
            progressStyle = appearance.progressStyle,
            followProgress = appearance.followProgress,
            onScrubFraction = { scrub = it },
            transparentBg = true,
            onSeekFraction = { fraction -> deskSeek(duration, fraction)?.let(onSeekTo) },
            modifier = Modifier.height(if (compact) 48.dp else 54.dp).semantics {
                stateDescription = "${formatMillis(elapsed)} / ${formatMillis(duration)}"
            }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (ms in listOf(elapsed, duration)) {
                Text(formatMillis(ms), fontFamily = MonoFont, fontSize = 13.sp, maxLines = 1, color = deskMist)
            }
        }
    }
}

private fun deskVeil(wide: Boolean, photo: Boolean): Brush {
    val opacity = when {
        wide && photo -> listOf(0f to .68f, .38f to .77f, .62f to .76f, .80f to .36f, 1f to .72f)
        wide -> listOf(0f to .56f, .29f to .27f, .47f to .64f, .74f to .04f, 1f to .54f)
        photo -> listOf(0f to .76f, .15f to .30f, .34f to .75f, .50f to .65f, .65f to .14f, 1f to .92f)
        else -> listOf(0f to .52f, .15f to .34f, .38f to .62f, .51f to .56f, .63f to .04f, .73f to .12f, 1f to .90f)
    }
    return Brush.verticalGradient(*opacity.map { (position, a) -> position to deskDark.copy(alpha = a) }.toTypedArray())
}
