package com.fieldnote.music.ui.player

import android.app.Activity
import android.content.res.Configuration
import android.view.WindowManager
import com.fieldnote.music.core.ui.AsciiFlowCanvas
import com.fieldnote.music.core.ui.rememberAsciiBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.lyricPatternBackground
import com.fieldnote.music.core.ui.LedState
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard
import com.fieldnote.music.core.ui.StatusLed
import com.fieldnote.music.core.ui.WaveformBar
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DeskModeScreen(
    state: PlaybackUiState,
    appearance: AppearanceConfig,
    onExit: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    // 桌搭模式期间保持屏幕常亮
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var nowText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val dateFmt = SimpleDateFormat("MM月dd日 · EEEE", Locale.getDefault())
        while (true) {
            val now = Date()
            nowText = timeFmt.format(now)
            dateText = dateFmt.format(now)
            delay(500L)
        }
    }

    val asciiBitmap = rememberAsciiBitmap(appearance.asciiImagePath)
    var showControls by remember { mutableStateOf(true) }
    val track = state.currentTrack
    val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    val activeLyricIndex = remember(state.lyrics, state.positionMs) {
        state.lyrics.indexOfLast { it.timeMs <= state.positionMs + 300L }
    }
    val curLyric = state.lyrics.getOrNull(activeLyricIndex)?.text
    val nextLyric = state.lyrics.getOrNull(activeLyricIndex + 1)?.text

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0E))
    ) {
        // 全屏流动的彩色 ASCII 桌搭画布
        AsciiFlowCanvas(
            isPlaying = state.isPlaying,
            sourceBitmap = asciiBitmap,
            cellSize = 11.dp,
            modifier = Modifier.fillMaxSize()
        )

        // 柔和压暗层，保证大号时钟和歌词清晰不刺眼
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showControls = !showControls }
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧超大等宽数字时钟
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusLed(state = if (state.isPlaying) LedState.ONLINE else LedState.IDLE, size = 8.dp)
                        Text("FIELDNOTE DESK · $dateText", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = nowText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = MonoFont,
                            fontSize = 62.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-2).sp
                        ),
                        color = Color.White
                    )
                    if (track != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "${track.title} — ${track.artist}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // 右侧实时歌词 + 进度条
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Text(
                            text = curLyric ?: (track?.title ?: "待机中"),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            color = FieldnoteColors.TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!nextLyric.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = nextLyric,
                                style = MaterialTheme.typography.bodyMedium,
                                color = FieldnoteColors.TextTertiary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    WaveformBar(
                        progress = progress,
                        seedKey = track?.id ?: "desk",
                        isPlaying = state.isPlaying,
                        progressStyle = appearance.progressStyle,
                        transparentBg = true,
                        onSeekFraction = { frac -> onSeekTo((state.durationMs * frac).toLong()) }
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶部日期与状态灯
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusLed(state = if (state.isPlaying) LedState.ONLINE else LedState.IDLE, size = 8.dp)
                        Text("DESK STANDBY · $dateText", style = MaterialTheme.typography.labelSmall)
                    }
                    if (showControls) {
                        NeuButton(onClick = onExit, cornerRadius = 99.dp, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "退出桌搭", tint = FieldnoteColors.TextPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // 中央超大等宽时钟 + 实时歌词
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = nowText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontFamily = MonoFont,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-2).sp
                        ),
                        color = FieldnoteColors.TextPrimary
                    )
                    if (track != null) {
                        Text(
                            text = "${track.title} · ${track.artist}",
                            style = MaterialTheme.typography.labelMedium,
                            color = FieldnoteColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!curLyric.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = curLyric,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.55f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 8f
                                    )
                                ),
                                color = FieldnoteColors.TextPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!nextLyric.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = nextLyric,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.45f),
                                            offset = Offset(0f, 1f),
                                            blurRadius = 6f
                                        )
                                    ),
                                    color = FieldnoteColors.TextSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // 底部进度条 + 轻触控制浮层
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WaveformBar(
                        progress = progress,
                        seedKey = track?.id ?: "desk",
                        isPlaying = state.isPlaying,
                        progressStyle = appearance.progressStyle,
                        transparentBg = true,
                        onSeekFraction = { frac -> onSeekTo((state.durationMs * frac).toLong()) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatMillis(state.positionMs), style = MaterialTheme.typography.labelSmall)
                        Text(formatMillis(state.durationMs), style = MaterialTheme.typography.labelSmall)
                    }
                    if (showControls) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeuButton(onClick = onPrevious, cornerRadius = 99.dp, modifier = Modifier.size(46.dp)) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = FieldnoteColors.TextPrimary)
                            }
                            NeuButton(onClick = onTogglePlayPause, isCharcoal = true, cornerRadius = 99.dp, modifier = Modifier.size(58.dp)) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "播放暂停",
                                    tint = FieldnoteColors.ShadowLight
                                )
                            }
                            NeuButton(onClick = onNext, cornerRadius = 99.dp, modifier = Modifier.size(46.dp)) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = FieldnoteColors.TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // 横屏右上角退出按钮
        if (isLandscape && showControls) {
            NeuButton(
                onClick = onExit,
                cornerRadius = 99.dp,
                modifier = Modifier.align(Alignment.TopEnd).size(38.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "退出桌搭", tint = FieldnoteColors.TextPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}}
