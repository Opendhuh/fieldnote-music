package com.fieldnote.music.ui.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.prefs.UiFramework
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.theme.neumorphicRaised
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun PlayerHeader(track: Track, playing: Boolean, back: () -> Unit, queue: () -> Unit) {
    val id = Colors.FrameworkId
    var choosing by remember { mutableStateOf(false) }
    val app = LocalContext.current.applicationContext as FieldnoteApp
    val label = Colors.Framework.label
    val status = if (playing) "正在播放" else "已暂停"
    val trim = when (id) {
        "brutal" -> Modifier.background(Color(0xffdfff37)).border(3.dp, Color.Black)
        "paper", "construct", "scope" -> Modifier.drawBehind {
            drawLine(Colors.TextPrimary, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
        else -> Modifier
    }
    val ink = when (id) {
        "brutal" -> Color.Black
        "night", "future", "scope", "maximal" -> Colors.AccentInk
        else -> Colors.TextPrimary
    }
    Row(Modifier.fillMaxWidth().then(trim), verticalAlignment = Alignment.CenterVertically) {
        PlayerKey("返回", Modifier.size(48.dp), back, small = true) {
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(28.dp), tint = ink)
        }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = "切换界面框架") { choosing = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val level by animateFloatAsState(if (playing) 1f else .3f, tween(Colors.MotionMs), label = "level")
                if (id != "maximal") Canvas(Modifier.size(15.dp, 14.dp)) {
                    val step = size.width / 4f
                    listOf(.40f, .86f, 1f, .57f).forEachIndexed { i, mark ->
                        val x = (i + .5f) * step
                        drawLine(if (id == "brutal") ink else Colors.AccentInk, Offset(x, size.height),
                            Offset(x, size.height * (1 - mark * level)), step * .56f)
                    }
                }
                Spacer(Modifier.width(7.dp))
                Text(label, modifier = Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(20.dp), tint = ink)
            }
            Text("$status · ${track.source.tag} / ${track.qualityTag}", fontFamily = FontFamily.Monospace,
                color = if (id == "brutal") Color.Black else Colors.TextSecondary, fontSize = 10.sp,
                lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            DropdownMenu(
                expanded = choosing, onDismissRequest = { choosing = false },
                modifier = Modifier.widthIn(min = 211.dp).heightIn(max = 396.dp),
                containerColor = Colors.SurfaceRaised
            ) {
                UiFramework.entries.forEach { item ->
                    val active = item == Colors.Framework
                    DropdownMenuItem(
                        text = { Text(item.label, color = Colors.TextPrimary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal) },
                        leadingIcon = {
                            Box(Modifier.size(24.dp).background(Color(item.theme.previewBgHex))
                                .border(1.dp, Colors.BorderHairline), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(12.dp).background(Color(item.accent.hex)))
                            }
                        },
                        trailingIcon = {
                            if (active) Icon(Icons.Rounded.Check, "已选中", tint = Colors.AccentInk)
                        },
                        onClick = {
                            choosing = false
                            if (!active) app.appearanceStore.selectFramework(item)
                        }
                    )
                }
            }
        }
        PlayerKey("播放目录", Modifier.size(48.dp), queue, small = true) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = ink)
        }
    }
}

@Composable
internal fun CurrentTrackMenuKey(track: Track) {
    val openMenu = LocalTrackMenu.current
    PlayerKey("更多操作，${track.title}", Modifier.size(48.dp), { openMenu(track) },
        small = true, shortcut = true) { ink ->
        Icon(Icons.Rounded.MoreVert, null, tint = ink)
    }
}

/** List rows keep a long-press shortcut to their original add-to-playlist action. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TrackMenuIcon(
    track: Track,
    tint: Color = Colors.TextSecondary,
    onAddToPlaylist: (() -> Unit)? = null
) {
    val openMenu = LocalTrackMenu.current
    Icon(
        imageVector = Icons.Rounded.MoreVert,
        contentDescription = "更多操作，${track.title}",
        tint = tint,
        modifier = Modifier.size(48.dp)
            .clip(RoundedCornerShape(Colors.Framework.radius.dp))
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = if (onAddToPlaylist != null) "加入歌单" else null,
                onLongClick = onAddToPlaylist,
                onClick = { openMenu(track) }
            )
            .padding(12.dp)
    )
}

@Composable
internal fun FavoriteKey(trackId: String, favorite: Boolean, like: () -> Unit) {
    val motion = remember(trackId) { Animatable(1f) }
    val ornate = Colors.FrameworkId == "maximal"
    val quiet = Colors.ReduceMotion
    var previous by remember(trackId) { mutableStateOf(favorite) }
    LaunchedEffect(trackId, favorite, quiet) {
        val changed = previous != favorite
        previous = favorite
        if (!quiet && changed) {
            motion.snapTo(0f)
            motion.animateTo(1f, tween(if (ornate) 480 else 315))
        } else motion.snapTo(1f)
    }
    Box(Modifier.size(48.dp)) {
        PlayerKey(if (favorite) "取消收藏" else "收藏", Modifier.fillMaxSize(), like,
            small = true, checked = favorite) { base ->
            Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                Modifier.size(27.dp).graphicsLayer {
                    val pulse = sin(motion.value * PI).toFloat()
                    scaleX = 1f + .23f * pulse
                    scaleY = scaleX
                    rotationZ = -pulse * 8f
                }, tint = if (favorite) Colors.AccentInk else base)
        }
        if (favorite && !quiet) Canvas(Modifier.matchParentSize()) {
            val t = motion.value
            if (t >= 1f) return@Canvas
            val n = if (ornate) 12 else 6
            repeat(n) { i ->
                val rad = i * PI * 2 / n
                val distance = size.width * (.21f + t * if (ornate) .69f else .49f)
                val point = center + Offset(cos(rad).toFloat(), sin(rad).toFloat()) * distance
                val len = (if (ornate) 4.5.dp else 2.7.dp).toPx() * sin(PI * t).toFloat()
                val ink = if (ornate && i % 2 == 0) Color(0xffff75a5) else Colors.AccentInk
                drawLine(ink, point - Offset(len, 0f), point + Offset(len, 0f), 1.3.dp.toPx())
                drawLine(ink, point - Offset(0f, len), point + Offset(0f, len), 1.3.dp.toPx())
            }
        }
    }
}

@Composable
internal fun TransportKeys(
    state: PlaybackUiState, play: () -> Unit, onPrevious: () -> Unit,
    onNext: () -> Unit, loop: () -> Unit, queue: () -> Unit
) {
    val id = Colors.FrameworkId
    val panel = when (id) {
        "alloy" -> Modifier.background(Color(0xff43484e), RoundedCornerShape(6.dp)).padding(2.dp)
        "ice", "future" -> {
            val rounding = RoundedCornerShape(if (id == "ice") 22.dp else 45.dp)
            Modifier.background(Colors.SurfaceRaised, rounding).border(1.dp, Colors.BorderHairline, rounding)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        }
        "construct" -> Modifier.background(Colors.TextPrimary)
        else -> Modifier
    }
    val gap = when (id) {
        "alloy" -> 2.dp
        "construct" -> 0.dp
        "brutal" -> 7.dp
        else -> 5.dp
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).then(panel),
        horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        val secondary = Modifier.weight(1f).height(if (id == "alloy") 60.dp else 52.dp)
        PlayerKey(state.loopMode.label, secondary, loop) {
            val icon = when (state.loopMode) {
                LoopMode.LIST -> Icons.Rounded.Repeat
                LoopMode.SINGLE -> Icons.Rounded.RepeatOne
                LoopMode.SHUFFLE -> Icons.Rounded.Shuffle
            }
            Icon(icon, null, Modifier.size(22.dp), tint = it)
        }
        PlayerKey("上一首", secondary, onPrevious) {
            Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(27.dp), tint = it)
        }
        PlayerKey(if (state.isPlaying) "暂停" else "播放", Modifier.weight(1.38f)
            .height(if (id == "alloy") 60.dp else 66.dp), play, primary = true) { color ->
            Crossfade(state.isPlaying, animationSpec = tween(Colors.MotionMs), label = "transport") {
                Icon(if (it) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null,
                    Modifier.size(34.dp), tint = color)
            }
        }
        PlayerKey("下一首", secondary, onNext) {
            Icon(Icons.Rounded.SkipNext, null, Modifier.size(27.dp), tint = it)
        }
        PlayerKey("播放目录", secondary, queue) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(24.dp), tint = it)
        }
    }
}

@Composable
internal fun ShortcutKeys(
    lyrics: Boolean, count: Int, compact: Boolean, toggle: () -> Unit,
    desk: () -> Unit, jump: () -> Unit, queue: () -> Unit
) {
    val font = if (compact) 12.sp else 13.sp
    val name = if (lyrics) "看封面" else "歌词"
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        fun key(weight: Float) = Modifier.weight(weight).heightIn(min = 48.dp)
        PlayerKey(name, key(.9f), toggle, shortcut = true, checked = lyrics) {
            Text(name, color = it, fontSize = font, fontWeight = FontWeight.Bold)
        }
        PlayerKey("桌搭模式", key(1.5f), desk, primary = true, shortcut = true) { tint ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!compact) {
                    Icon(Icons.Rounded.DesktopWindows, null, Modifier.size(18.dp), tint = tint)
                    Spacer(Modifier.width(5.dp))
                }
                Text("桌搭模式", color = tint, fontSize = font, fontWeight = FontWeight.Bold)
            }
        }
        PlayerKey("快进 15 秒", key(.82f), jump, shortcut = true) {
            Text("+15s", color = it, fontSize = font, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        PlayerKey("播放目录，共 $count 首", key(1.12f), queue, shortcut = true) {
            Text("目录 ($count)", color = it, fontSize = font, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PlayerKey(
    label: String, modifier: Modifier, onClick: () -> Unit, primary: Boolean = false,
    small: Boolean = false, shortcut: Boolean = false, checked: Boolean? = null,
    content: @Composable (Color) -> Unit
) {
    val id = Colors.FrameworkId
    val tactile = remember { MutableInteractionSource() }
    val down by tactile.collectIsPressedAsState()
    val displacement by animateFloatAsState(if (down) 1f else 0f,
        tween(if (down) 35 else Colors.MotionMs), label = "key travel")
    val view = LocalView.current
    val raw = id == "brutal"
    val physical = id == "alloy" || id == "scope"
    val pressed = down || (checked == true && shortcut)
    val factory = Color(Colors.Framework.accent.hex) == Colors.AccentLime
    val accent = when {
        id == "alloy" && factory -> Color(0xffff7721)
        raw && factory -> Color(0xffdfff37)
        else -> Colors.AccentLime
    }
    val radius = when {
        raw || id == "construct" -> 0
        shortcut -> Colors.Framework.radius
        id == "neu" || id == "dark" || id == "night" || id == "paper" || id == "maximal" || id == "future" -> 48
        else -> Colors.Framework.radius
    }
    val shape = RoundedCornerShape(radius.dp)
    val inset = id == "neu" || id == "dark"
    val base = when {
        id == "graphite" && primary && down -> Colors.TextPrimary
        primary -> accent
        raw -> Colors.SurfaceRaised
        shortcut && checked == true -> Colors.TextPrimary
        shortcut -> Colors.SurfaceRaised
        else -> Color.Transparent
    }
    val ink = when {
        primary && id == "graphite" && down -> Colors.OriginalCanvasBase
        primary && factory && (raw || id == "alloy") -> Color.Black
        primary -> Colors.OnAccent
        !raw && shortcut && checked == true -> Colors.OriginalCanvasBase
        !shortcut && !small && id == "construct" -> Colors.OriginalCanvasBase
        !small && !shortcut && id == "alloy" -> Color(0xff14171a)
        !small && !shortcut && id == "scope" -> Color.White
        else -> Colors.TextPrimary
    }
    val quiet = Colors.ReduceMotion
    val travel = if (quiet) Modifier else Modifier.graphicsLayer {
        translationY = displacement * (if (raw) 4.dp else 2.dp).toPx()
        if (raw) translationX = translationY
        if (!raw && primary) {
            scaleX = 1f - displacement * .06f
            scaleY = scaleX
        }
    }
    val skin = when {
        raw -> Modifier.drawBehind {
            if (!quiet && !down) drawRect(Colors.TextPrimary, Offset(3.dp.toPx(), 3.dp.toPx()), size)
        }.background(base).border(2.5.dp, Colors.TextPrimary)
        inset && !quiet -> when {
            pressed || (small && checked == true) -> Modifier.neumorphicPressed(radius.dp,
                backgroundColor = if (base == Color.Transparent) Colors.SurfaceRecessed else base)
            else -> Modifier.neumorphicRaised(radius.dp, elevation = 3.dp, blurRadius = 7.dp,
                backgroundColor = if (base == Color.Transparent) Colors.SurfaceRaised else base)
        }
        physical && !small && !shortcut -> {
            val plate = when {
                primary -> listOf(accent, accent)
                id == "alloy" -> listOf(Color(0xfff4f4f4), Color(0xffbdc1c2))
                else -> listOf(Color(0xff32433c), Color(0xff17231f))
            }
            Modifier.background(Brush.verticalGradient(plate), shape).drawBehind {
                if (!down) drawLine(Color.Black.copy(alpha = .40f), Offset(0f, size.height),
                    Offset(size.width, size.height), 6.dp.toPx())
            }
        }
        id == "maximal" || (primary && (id == "paper" || id == "night")) ->
            Modifier.background(base, shape).border(1.dp, Colors.AccentInk, shape)
        shortcut -> Modifier.background(base, shape).border(if (id == "construct") 2.dp else 1.dp,
            if (primary || checked == true) Colors.AccentInk else Colors.BorderHairline, shape)
        else -> Modifier.background(base, shape)
    }
    Box(modifier.then(travel).then(skin).clip(shape)
        .semantics {
            contentDescription = label
            if (checked != null) selected = checked
        }
        .clickable(interactionSource = tactile, indication = null, role = Role.Button) {
            if (Colors.HapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }, contentAlignment = Alignment.Center) { content(ink) }
}
