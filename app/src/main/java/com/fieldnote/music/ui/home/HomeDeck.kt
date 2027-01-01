package com.fieldnote.music.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.core.theme.neumorphicRaised
import com.fieldnote.music.core.theme.readableOn
import com.fieldnote.music.core.ui.AsciiFlowCanvas
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.core.ui.rememberAsciiBitmap
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.player.TrackMenuIcon

internal val homeId get() = Colors.FrameworkId
internal val homeSoft get() = homeId == "neu" || homeId == "dark"
internal val homePoster get() = homeId == "construct" || homeId == "brutal"
internal val homeRadius get() = Colors.Framework.radius.dp
internal val homeShape get() = RoundedCornerShape(homeRadius)
internal val homeFont get() = when (homeId) {
    "paper", "night", "maximal" -> FontFamily.Serif
    "scope" -> MonoFont
    else -> SansFont
}
internal val homeDetail get() = when (homeId) {
    "brutal" -> Color(0xFFDFFF37)
    "construct" -> Color(0xFFDB3821)
    "maximal" -> Color(0xFFFF75A5)
    "alloy" -> Color(0xFFFF722A)
    "future" -> Color(0xFFA29CFF)
    "ice" -> Color(0xFF82DFEB)
    else -> Colors.AccentLime
}

internal fun Modifier.homeLift(): Modifier = when {
    Colors.ReduceMotion -> this
    homeSoft -> neumorphicRaised(homeRadius, 4.dp, 9.dp)
    homeId == "brutal" -> {
        val ink = Colors.TextPrimary
        drawBehind { drawRect(ink, Offset(3.dp.toPx(), 3.dp.toPx()), size) }
    }
    else -> this
}

/** React to the actual press, including cancellation on a scroll or navigation gesture. */
@Composable
internal fun Modifier.homeAction(
    enabled: Boolean = true, label: String? = null, onClick: () -> Unit
): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val poster = homeId == "brutal"
    val mechanical = homeId == "alloy" || homeId == "scope"
    val animate = !Colors.ReduceMotion && !opticalLibrary
    val depth = animateFloatAsState(
        if (pressed && animate) 1f else 0f,
        tween(if (pressed) 65 else Colors.MotionMs),
        label = "Library key"
    )
    val motion = if (animate) Modifier.graphicsLayer {
        val value = depth.value
        if (poster || mechanical) {
            translationY = 2.5.dp.toPx() * value
            if (poster) translationX = translationY
        } else {
            scaleX = 1f - .036f * value
            scaleY = scaleX
        }
    } else Modifier
    return then(motion).clickable(
        interactionSource = interactions, indication = LocalIndication.current, enabled = enabled,
        role = Role.Button, onClickLabel = label
    ) {
        if (Colors.HapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

@Composable
internal fun PlayerDeck(
    state: PlaybackUiState,
    asciiImagePath: String?,
    asciiColumns: Int,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val id = homeId
    val soft = homeSoft
    val playing = state.isPlaying
    val wide = id == "graphite" || id == "brutal" || id == "maximal"
    val mechanical = id == "alloy" || id == "scope"
    val surface = if (soft) Modifier.homeLift().background(Colors.SurfaceRaised, homeShape) else Modifier
    Column(surface.fillMaxWidth()) {
        val background = when (id) {
            "scope" -> Color(0xFF081614)
            "alloy" -> Color(0xFF11191A)
            "maximal" -> Color(0xFF3E0E2E)
            "graphite", "brutal" -> Color(0xFF131417)
            else -> Colors.SurfaceRaised
        }
        val stroke = when {
            soft && !Colors.ReduceMotion -> Modifier
            homePoster -> Modifier.border(if (id == "brutal") 3.dp else 2.dp, Colors.TextPrimary)
            mechanical -> Modifier.border(4.dp, Color(0xFF32383A), homeShape)
            id == "maximal" -> Modifier.border(2.dp, Colors.AccentLime, homeShape)
            else -> Modifier.border(1.dp, Colors.BorderHairline, homeShape)
        }
        val ink = Colors.TextPrimary
        val accent = Colors.AccentLime
        val detail = homeDetail
        val scale = LocalDensity.current.fontScale
        val current = state.currentTrack
        val displayHeight = 184.dp + 128.dp * (scale - 1f).coerceAtLeast(0f)
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(displayHeight)
                .then(if (soft) Modifier else Modifier.homeLift())
                .then(stroke).clip(homeShape).background(background)
                .clickable(role = Role.Button,
                    onClickLabel = if (current != null) "打开播放页" else "搜索歌曲或歌手", onClick = onOpen)
        ) {
            if (!Colors.ReduceMotion || id == "construct") {
                Canvas(Modifier.matchParentSize().graphicsLayer()) { drawDeckPrint(id, ink, accent, detail) }
            }
            val small = maxWidth < 315.dp || scale > 1.2f
            val thumbnailSize = minOf(maxWidth * (if (small) .34f else .41f), 166.dp)
            val cover = when (id) {
                "maximal" -> Modifier.fillMaxHeight().width(minOf(maxWidth * .56f, 210.dp))
                    .align(Alignment.Center).padding(top = 7.dp)
                "graphite", "brutal" -> Modifier.matchParentSize()
                else -> Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(thumbnailSize)
            }
            DeckCover(
                current?.coverUrl, asciiImagePath, asciiColumns, playing,
                if (id == "dark" && !Colors.ReduceMotion) state.positionMs else 0L, cover
            )
            if (id == "paper" && !Colors.ReduceMotion) {
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)
                    .size(thumbnailSize), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.offset(y = (-7).dp).rotate(-6f).size(62.dp, 16.dp)
                        .background(Color(0xCDE3C799)))
                }
            }
            if (wide) {
                Box(Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(.65f), .28f to Color.Black.copy(.05f),
                        .7f to Color.Black.copy(.56f), 1f to Color.Black.copy(.94f)
                    )
                ))
            }
            val inset = if (small) 12.dp else 16.dp
            DeckReadout(
                state, wide, mechanical, small,
                Modifier.fillMaxHeight().padding(
                    start = inset,
                    end = if (wide) inset else thumbnailSize + 28.dp,
                    top = 13.dp, bottom = 13.dp
                ).fillMaxWidth()
            )
            if (current != null) {
                Box(Modifier.align(Alignment.TopEnd), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(32.dp).background(Color.Black.copy(alpha = .65f), CircleShape))
                    TrackMenuIcon(current, Color.White)
                }
            }
        }
        val joined = mechanical || id == "construct"
        Row(
            Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (joined) Arrangement.spacedBy(if (mechanical) 5.dp else 0.dp)
                else Arrangement.SpaceEvenly
        ) {
            val key = if (joined) Modifier.weight(1f) else Modifier
            val ready = current != null || state.queue.isNotEmpty()
            TransportKey(Icons.Rounded.SkipPrevious, "上一首", key, ready, false, onPrevious)
            TransportKey(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (playing) "暂停" else "播放", key, ready, true, onToggle
            )
            TransportKey(Icons.Rounded.SkipNext, "下一首", key, ready, false, onNext)
        }
    }
}

@Composable
private fun DeckCover(
    url: String?, path: String?, columns: Int, playing: Boolean, positionMs: Long, modifier: Modifier
) {
    val id = homeId
    val detail = homeDetail
    val quiet = Colors.ReduceMotion
    val vinyl = id == "dark"
    val cd = id == "ice" || id == "future"
    val filter = remember(id) {
        if (id == "construct" || id == "scope") ColorFilter.colorMatrix(ColorMatrix().apply {
            setToSaturation(0f)
        }) else null
    }
    val shape = when (id) {
        "dark", "ice", "future", "construct" -> CircleShape
        "maximal" -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50)
        "graphite", "brutal", "paper" -> RectangleShape
        else -> homeShape
    }
    val frame = when {
        id == "paper" -> Modifier.rotate(if (quiet) 0f else 4f).shadow(4.dp)
            .background(Color(0xFFFFFEF7)).padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 14.dp)
        id == "maximal" -> Modifier.border(2.dp, Colors.AccentLime, shape).padding(3.dp)
            .border(1.dp, Color(0xFFFFF4D6).copy(alpha = .78f), shape).padding(2.5.dp)
            .border(1.dp, Color(0xFFD97896).copy(alpha = .75f), shape).padding(2.dp)
        id == "construct" -> Modifier.border(3.dp, Colors.SurfaceRaised, shape).padding(3.dp)
        id == "scope" -> Modifier.border(1.dp, Colors.AccentLime, shape).padding(2.dp)
        id == "night" -> Modifier.border(1.dp, Color(0x88EAF4FF), shape).padding(5.dp)
        id == "neu" -> Modifier.homeLift().padding(4.dp)
        cd -> Modifier.border(2.dp, detail, shape).padding(5.dp)
            .border(4.dp, detail.copy(.4f), shape).padding(5.dp)
        else -> Modifier
    }
    var imageFailed by remember(url) { mutableStateOf(false) }
    Box(modifier.then(frame).clip(shape).background(Color(0xFF151820)), contentAlignment = Alignment.Center) {
        if (vinyl) Canvas(Modifier.matchParentSize().graphicsLayer()) {
            repeat(18) { i ->
                drawCircle(Color(0xFF393B42), size.minDimension * (.31f + .01f * i), style = Stroke(.5.dp.toPx()))
            }
        }
        val image = if (vinyl) Modifier.fillMaxSize(.62f).clip(CircleShape) else Modifier.fillMaxSize()
        if (!path.isNullOrBlank() || url.isNullOrBlank() || imageFailed) {
            AsciiFlowCanvas(
                isPlaying = playing, sourceBitmap = rememberAsciiBitmap(path), modifier = image,
                columnsOverride = columns, reduceMotion = quiet, flowTint = detail
            )
        } else {
            val context = LocalContext.current
            val duration = Colors.MotionMs
            val artwork = remember(context, url, duration) {
                ImageRequest.Builder(context).data(url).apply {
                    if (duration > 0) crossfade(duration)
                }.build()
            }
            // The player's 100 ms clock also drives the LP. No independent
            // animation loop, and a seek never spins through intervening tracks.
            val rotation = if (vinyl && !quiet) {
                val target = positionMs / 50f
                val angle = remember(url) { Animatable(target) }
                LaunchedEffect(target, angle, playing) {
                    if (playing && target - angle.value in 0f..9f) {
                        angle.animateTo(target, tween(100, easing = LinearEasing))
                    } else angle.snapTo(target)
                }
                Modifier.graphicsLayer { rotationZ = angle.value % 360f }
            } else Modifier
            AsyncImage(
                model = artwork, contentDescription = null, modifier = image.then(rotation),
                contentScale = ContentScale.Crop,
                colorFilter = filter, onError = { imageFailed = true }
            )
        }
        if (vinyl || id == "ice") {
            Box(Modifier.size(if (vinyl) 10.dp else 19.dp).clip(CircleShape)
                .background(Colors.OriginalCanvasBase).border(1.dp, Color.White, CircleShape))
        }
    }
}

@Composable
private fun DeckReadout(
    state: PlaybackUiState, wide: Boolean, mechanical: Boolean, small: Boolean, modifier: Modifier
) {
    val current = state.currentTrack
    val id = homeId
    val centered = id == "maximal"
    val raw = id == "brutal"
    val fg = if (wide || mechanical) Color.White else Colors.TextPrimary
    val secondary = if (wide || mechanical) Color(0xFFDBE1E5) else Colors.TextSecondary
    val accent = when {
        mechanical -> readableOn(homeDetail, Color(0xFF11191A))
        raw -> homeDetail
        wide -> Color.White
        else -> Colors.AccentInk
    }
    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    val line = state.currentLyricLine()?.text.orEmpty()
    val status = when {
        state.isLoading -> "LOADING"
        current == null -> "STANDBY"
        state.isPlaying -> "PLAYING"
        else -> "PAUSED"
    }
    val title = current?.title ?: "选择曲目"
    val headingSize = when {
        (small && !wide) || (title.length > 6 && !wide) -> 18
        title.length > 5 -> 22
        homePoster -> 30
        else -> 26
    }
    val badge = when {
        raw -> Modifier.background(Color.Black).padding(horizontal = 5.dp)
        wide -> Modifier.background(Color(0x77000000), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp)
        else -> Modifier
    }
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        Text(
            "● $status" + (current?.let { "  /  ${it.source.tag}" } ?: ""),
            modifier = if (wide && current != null) {
                Modifier.padding(start = if (centered) 36.dp else 0.dp, end = 36.dp).then(badge)
            } else badge,
            fontFamily = MonoFont, color = accent, fontSize = 10.sp,
            lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (wide) Spacer(Modifier.weight(1f))
        Text(
            title, modifier = if (raw) Modifier.background(homeDetail).padding(horizontal = 6.dp) else Modifier,
            color = if (raw) Color.Black else fg, fontWeight = FontWeight.Black, fontFamily = homeFont,
            fontSize = headingSize.sp, lineHeight = (headingSize + 6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(current?.artist ?: "FIELDNOTE  /  MK-I", modifier = badge,
            color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = 14.sp, lineHeight = 20.sp)
        if (line.isNotBlank()) {
            Text(line, color = secondary, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (wide) Spacer(Modifier.height(5.dp))
        Text("${formatMillis(state.positionMs)} / ${formatMillis(state.durationMs)}",
            color = secondary, fontFamily = MonoFont, fontSize = 11.sp, lineHeight = 16.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (wide) Spacer(Modifier.height(6.dp))
        val played = if (wide || mechanical) readableOn(homeDetail, Color(0xFF16171A)) else Colors.AccentInk
        Canvas(Modifier.fillMaxWidth().height(if (mechanical || homeSoft) 6.dp else 3.dp)) {
            val segments = when (id) {
                "dark" -> 20
                "scope", "alloy" -> 36
                else -> 1
            }
            val step = size.width / segments
            repeat(segments) { i ->
                val x = i * step
                val w = if (segments == 1) step else step * .7f
                drawRect(fg.copy(alpha = .23f), Offset(x, 0f), Size(w, size.height))
                val part = (progress * size.width - x).coerceIn(0f, w)
                if (part > 0f) drawRect(played, Offset(x, 0f), Size(part, size.height))
            }
            if (id == "neu") drawCircle(played, 5.dp.toPx(), Offset(size.width * progress, center.y))
        }
    }
}

@Composable
private fun TransportKey(
    icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean, primary: Boolean, onClick: () -> Unit
) {
    val soft = homeSoft
    val id = homeId
    val industrial = id == "scope" || id == "alloy"
    val radius = when {
        soft || id == "maximal" || id == "paper" || id == "ice" || id == "future" -> 30.dp
        else -> homeRadius
    }
    val shape = RoundedCornerShape(radius)
    val fill = when {
        soft -> Colors.SurfaceRaised
        primary && industrial -> homeDetail
        primary -> Colors.AccentLime
        id == "construct" -> Colors.TextPrimary
        else -> Colors.SurfaceRaised
    }
    val tint = when {
        primary && soft -> Colors.AccentInk
        primary && industrial -> readableOn(Color.Black, homeDetail)
        primary -> Colors.OnAccent
        id == "construct" -> Colors.OriginalCanvasBase
        else -> Colors.TextPrimary
    }
    val width = when {
        soft && primary -> 56.dp
        soft -> 48.dp
        primary && (id == "future" || id == "ice") -> 84.dp
        id == "brutal" -> 76.dp
        else -> 55.dp
    }
    val border = when {
        id == "brutal" -> Modifier.border(2.dp, Colors.TextPrimary, shape)
        industrial || (soft && Colors.ReduceMotion) -> Modifier.border(1.dp, Colors.BorderHairline, shape)
        else -> Modifier
    }
    Box(
        modifier.width(width).height(if (soft && primary) 56.dp else 48.dp)
            .homeAction(enabled, onClick = onClick)
            .then(if (industrial && !Colors.ReduceMotion) Modifier.shadow(3.dp, shape) else Modifier.homeLift())
            .clip(shape).background(fill).then(border),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, Modifier.size(if (primary) 28.dp else 25.dp),
            tint = tint.copy(alpha = if (enabled) 1f else .48f))
    }
}
