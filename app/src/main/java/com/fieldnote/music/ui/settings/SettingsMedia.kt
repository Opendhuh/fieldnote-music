package com.fieldnote.music.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.prefs.*
import com.fieldnote.music.core.theme.FieldnoteColors as C
import com.fieldnote.music.core.theme.builtInImage
import com.fieldnote.music.core.theme.lyricPatternBackground
import com.fieldnote.music.core.theme.playerViewportFrame
import com.fieldnote.music.core.ui.AsciiFlowCanvas
import com.fieldnote.music.core.ui.WaveformBar
import com.fieldnote.music.core.ui.rememberAsciiBitmap
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.ui.player.PlayerArtwork
import com.fieldnote.music.ui.player.playingFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val sampleTrack = Track(
    "preview", SourceType.LOCAL, "preview", "潮汐", "林澈", "", 252000
)

@Composable
internal fun ViewportPanel(
    a: AppearanceConfig, change: ChangeAppearance, openPlayer: () -> Unit, openLyrics: () -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val app = LocalContext.current.applicationContext as FieldnoteApp
    val state by app.playerController.state.collectAsState()
    val track = state.currentTrack ?: sampleTrack
    val follow = when (tab) {
        0 -> a.followCover
        1 -> a.followFrame
        else -> a.lyricBgStyle == a.framework.lyric
    }
    SettingsPanel {
        Column(
            Modifier.fillMaxWidth().clickable(onClick = if (tab == 2) openLyrics else openPlayer)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tab == 2) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 174.dp).playingFrame(a, state.isPlaying)
                        .clip(RoundedCornerShape(settingsRadius))
                        .background(C.SurfaceRaised).lyricPatternBackground(a.lyricBgStyle)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SettingHint("LYRICS  /  ${track.title}")
                    Text(state.currentLyricLine()?.text ?: "海风把夜色吹向远方",
                        color = C.AccentInk, fontWeight = FontWeight.Bold, maxLines = 2)
                    SettingHint(if (state.lyrics.isEmpty()) "示例歌词" else track.artist)
                }
            } else {
                PlayerArtwork(
                    track, a, state.isPlaying,
                    state.positionMs.toFloat() / state.durationMs.coerceAtLeast(1L),
                    state.currentIndex.coerceAtLeast(0) + 1, Modifier.size(174.dp)
                )
            }
            SettingHint(when {
                state.currentTrack == null -> if (tab == 2) "歌词页示例" else "播放页示例"
                tab == 2 -> "查看歌词页  ↗"
                else -> "查看播放页  ↗"
            })
        }
    }
    Tabs(listOf("封面形态", "视窗边框", "歌词底纹"), tab) { tab = it }
    if (tab == 2) {
        RestoreChoice(a.framework.lyric.label, follow) {
            change { it.copy(lyricBgStyle = it.framework.lyric) }
        }
    } else {
        FollowChoice(a, follow) {
            change {
                if (tab == 0) it.copy(followCover = true, coverStyle = it.framework.cover)
                else it.copy(followFrame = true, frameStyle = it.framework.frame)
            }
        }
    }
    when (tab) {
        0 -> SettingsGrid(CoverStyle.entries) { cover ->
            Choice(cover.label, !a.followCover && a.coverStyle == cover, {
                change { it.copy(followCover = false, coverStyle = cover) }
            }) {
                Icon(when (cover) {
                    CoverStyle.VINYL_RECORD -> Icons.Rounded.Album
                    CoverStyle.CASSETTE_DECK -> Icons.Rounded.VideoLabel
                    CoverStyle.TRANSPARENT_CD -> Icons.Rounded.Adjust
                    CoverStyle.FIELD_POLAROID -> Icons.Rounded.Photo
                    CoverStyle.SQUARE_CASE -> Icons.Rounded.CropSquare
                }, null, tint = C.AccentInk, modifier = Modifier.size(22.dp))
            }
        }
        1 -> SettingsGrid(FrameStyle.entries) { frame ->
            Choice(frame.label, !a.followFrame && a.frameStyle == frame, { change { it.copy(followFrame = false, frameStyle = frame) } }) {
                Box(Modifier.size(30.dp).playerViewportFrame(frame, 4.dp).padding(5.dp).background(C.SurfaceRecessed))
            }
        }
        else -> SettingsGrid(LyricBgStyle.entries) { texture ->
            Choice(texture.label, a.lyricBgStyle == texture, { change { it.copy(lyricBgStyle = texture) } }) {
                Box(Modifier.size(36.dp).background(C.SurfaceRecessed).lyricPatternBackground(texture))
            }
        }
    }
}

@Composable
private fun Tabs(labels: List<String>, current: Int, select: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { index, name ->
            SettingButton(name, Modifier.weight(1f).semantics { selected = current == index }, active = index == current) { select(index) }
        }
    }
}

@Composable
internal fun ProgressPanel(a: AppearanceConfig, change: ChangeAppearance) {
    val app = LocalContext.current.applicationContext as FieldnoteApp
    val state by app.playerController.state.collectAsState()
    val track = state.currentTrack ?: sampleTrack
    var fraction by rememberSaveable { mutableFloatStateOf(.333f) }
    var scrubbing by remember(track.id) { mutableStateOf<Float?>(null) }
    val shown = scrubbing ?: fraction
    val elapsed = (track.durationMs.coerceAtLeast(0L) / 1000 * shown).toInt()
    SettingsPanel {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = C.TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    SettingHint(track.artist)
                }
                SettingHint(if (a.followProgress) a.framework.label else a.progressStyle.label)
            }
            WaveformBar(
                progress = fraction, seedKey = track.id, isPlaying = !C.ReduceMotion,
                onSeekFraction = { fraction = it.coerceIn(0f, 1f) },
                onScrubFraction = { scrubbing = it },
                modifier = Modifier.fillMaxWidth().height(68.dp).semantics {
                    contentDescription = "预览进度"
                    progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                    setProgress { fraction = it.coerceIn(0f, 1f); true }
                },
                progressStyle = a.progressStyle, followProgress = a.followProgress
            )
            SettingHint("%02d:%02d   ·   拖动预览，不改变实际播放位置".format(elapsed / 60, elapsed % 60))
        }
    }
    FollowChoice(a, a.followProgress) { change { it.copy(followProgress = true, progressStyle = it.framework.progress) } }
    SettingsGrid(ProgressStyle.entries) { style ->
        val active = !a.followProgress && style == a.progressStyle
        val shape = RoundedCornerShape(settingsRadius)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(C.SurfaceRaised)
                .border(if (active) 2.dp else 1.dp, if (active) C.AccentInk else C.BorderHairline, shape)
                .semantics { selected = active }.clickable(role = Role.RadioButton) {
                    change { it.copy(progressStyle = style, followProgress = false) }
                }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SettingHint("0${style.ordinal + 1} / ${style.name.substringBefore('_')}")
                if (active) Icon(Icons.Rounded.Check, "已选", tint = C.AccentInk, modifier = Modifier.size(15.dp))
            }
            ProgressSample(style)
            Text(style.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.TextPrimary)
        }
    }
}

@Composable
private fun ProgressSample(style: ProgressStyle) {
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
        val mid = size.height / 2
        val unit = size.width / 36f
        val ink = C.AccentInk
        if (style == ProgressStyle.OSCILLOSCOPE) {
            val path = Path().apply {
                moveTo(0f, mid)
                repeat(100) { i ->
                    val x = i / 99f
                    lineTo(x * size.width, mid + mid * sin(x * PI * 15).toFloat() * (.1f + .75f * sin(x * 3.14f)))
                }
            }
            drawPath(path, ink, style = Stroke(width = 1.3.dp.toPx()))
        } else repeat(36) { i ->
            val x = unit * (i + .5f)
            val color = if (i < 17) ink else C.TextSecondary.copy(alpha = .6f)
            val sizeY = when (style) {
                ProgressStyle.CALIPER -> if (i % 5 == 0) mid * .85f else mid * .38f
                ProgressStyle.PULSE_ENERGY -> mid * .64f
                ProgressStyle.AURORA_LIQUID -> mid * (.42f + .23f * sin(i * .39f))
                else -> mid * (.13f + .75f * abs(sin(i * 1.43f) * sin(i * .19f)))
            }
            if (style == ProgressStyle.STAR_TRAIL) {
                drawCircle(color, if (i % 6 == 0) unit * .6f else unit * .28f, Offset(x, mid + sin(i * .24f) * mid * .65f))
            } else {
                val base = if (style == ProgressStyle.CALIPER) size.height else mid + sizeY
                drawLine(color, Offset(x, base - 2 * sizeY), Offset(x, base),
                    if (style == ProgressStyle.AURORA_LIQUID) unit * 1.12f else unit * .61f)
            }
        }
    }
}

private val landscapes = listOf("灯塔", "赤岸", "雾岭", "拱廊")

internal fun imageTitle(path: String?, empty: String): String = when {
    path == null -> empty
    builtInImage(path) != null -> landscapes.getOrNull(path.substringAfter(':').toIntOrNull() ?: -1) ?: empty
    else -> "本机图片"
}

internal fun savePhoto(context: Context, uri: Uri, ascii: Boolean): File {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val sample = maxOf(info.size.width, info.size.height) / 2048f
        if (sample > 1f) decoder.setTargetSize((info.size.width / sample).roundToInt().coerceAtLeast(1),
            (info.size.height / sample).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val output = File.createTempFile(if (ascii) "ascii_art_" else "custom_bg_", ".jpg", context.filesDir)
    try {
        output.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
        return output
    } catch (e: Exception) {
        output.delete()
        throw e
    } finally {
        bitmap.recycle()
    }
}

@Composable
internal fun ImagePanel(ascii: Boolean, a: AppearanceConfig, change: ChangeAppearance, desk: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val path = if (ascii) a.asciiImagePath else a.customBgPath
    val currentPath by rememberUpdatedState(path)
    var busy by remember { mutableStateOf(false) }
    fun applyPhoto(next: String?) {
        val old = currentPath
        if (old == next && next != null) return
        change {
            when {
                ascii -> it.copy(asciiImagePath = next, asciiColumns = if (next == null) 96 else it.asciiColumns)
                next == null -> it.copy(customBgPath = null, customBgBlur = 16f, customBgDim = .45f)
                else -> it.copy(customBgPath = next)
            }
        }
        // Unreferenced images are collected on the next app launch.
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val file = withContext(Dispatchers.IO) { savePhoto(context, uri, ascii) }
                applyPhoto(file.absolutePath)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, "图片读取失败，已保留原设置", Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }
    val current = imageTitle(path, if (ascii) "默认草浪" else "默认底板")
    Box(Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(settingsRadius)).background(C.SurfaceRaised)) {
        if (ascii) {
            AsciiFlowCanvas(
                isPlaying = !C.ReduceMotion, modifier = Modifier.matchParentSize(),
                sourceBitmap = rememberAsciiBitmap(path), columnsOverride = a.asciiColumns,
                reduceMotion = C.ReduceMotion, flowTint = if (a.deskTint) C.AccentLime else null
            )
        } else {
            AsyncImage(
                model = builtInImage(path ?: "builtin:2") ?: path?.let { File(it) },
                contentDescription = "背景预览", contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(a.customBgBlur.dp)
            )
            Box(Modifier.matchParentSize().background(C.OriginalCanvasBase.copy(alpha = a.customBgDim)))
        }
        Text(if (ascii) "ASCII  /  ${a.asciiColumns}" else if (path == null) "雾岭 · 效果预览" else current,
            fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                .background(Color.Black.copy(alpha = .65f), RoundedCornerShape(4.dp)).padding(7.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (ascii) "字符画底图" else "背景图片", fontWeight = FontWeight.SemiBold, color = C.TextPrimary)
        SettingHint(current)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        landscapes.forEachIndexed { index, label ->
            val asset = "builtin:$index"
            val active = path == asset
            val shape = RoundedCornerShape(settingsRadius.coerceAtMost(10.dp))
            Column(
                Modifier.weight(1f).clip(shape).background(C.SurfaceRaised)
                    .border(if (active) 2.dp else 1.dp, if (active) C.AccentInk else C.BorderHairline, shape)
                    .semantics { selected = active }.clickable(enabled = !busy, role = Role.RadioButton) { applyPhoto(asset) }
                    .padding(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(builtInImage(asset), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(shape),
                    contentScale = ContentScale.Crop)
                Text((if (active) "✓ " else "") + label, color = C.TextPrimary, fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingButton(if (busy) "正在处理…" else "从相册选择", Modifier.weight(1f), active = true, enabled = !busy) {
            pick.launch("image/*")
        }
        SettingButton("恢复默认", Modifier.weight(1f), enabled = !busy) { applyPhoto(null) }
    }
    if (ascii) {
        val densities = listOf(64, 96, 128)
        Tabs(densities.map { "$it 列" }, densities.indexOf(a.asciiColumns)) { index ->
            change { it.copy(asciiColumns = densities[index]) }
        }
        SettingHint("桌搭模式与曲库共用字符画底图。")
        SettingButton("进入桌搭模式  ↗", Modifier.fillMaxWidth(), active = true, onClick = desk)
    } else {
        SettingsPanel {
            Column(Modifier.padding(14.dp)) {
                SettingHint("模糊度   ${a.customBgBlur.roundToInt()} dp")
                Slider(value = a.customBgBlur.coerceIn(0f,48f), onValueChange = { level -> change { it.copy(customBgBlur = level) } },
                    valueRange = 0f..48f, modifier = Modifier.semantics { contentDescription = "背景模糊度" })
                SettingHint("雾面遮罩   ${(a.customBgDim * 100).roundToInt()}%")
                Slider(value = a.customBgDim, onValueChange = { level -> change { it.copy(customBgDim = level) } },
                    modifier = Modifier.semantics { contentDescription = "雾面遮罩" })
            }
        }
        if (android.os.Build.VERSION.SDK_INT < 31) SettingHint("此系统版本仅支持雾面遮罩，模糊效果需要 Android 12。")
    }
}
