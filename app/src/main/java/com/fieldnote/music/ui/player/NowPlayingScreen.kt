package com.fieldnote.music.ui.player

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.prefs.CoverStyle
import com.fieldnote.music.core.theme.*
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.NeuCard
import com.fieldnote.music.core.ui.WaveformBar
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.player.PlaybackUiState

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
    onOpenDeskMode: () -> Unit = {}
) {
    val track = state.currentTrack ?: return
    val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    val (auroraPhase, auroraAlpha) = rememberAuroraState(state.isPlaying)
    var showLyrics by remember { mutableStateOf(false) }

    // 旋转黑胶 / 磁带卷轴角度（播放时匀速慢转，暂停时保持当前角度）
    var vinylAngle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.isPlaying, appearance.coverStyle) {
        if ((appearance.coverStyle == CoverStyle.VINYL_RECORD || appearance.coverStyle == CoverStyle.CASSETTE_DECK || appearance.coverStyle == CoverStyle.TRANSPARENT_CD) && state.isPlaying) {
            while (true) {
                vinylAngle = (vinylAngle + if (appearance.coverStyle == CoverStyle.CASSETTE_DECK) 1.35f else 0.45f) % 360f
                kotlinx.coroutines.delay(16L)
            }
        }
    }

    val activeLyricIndex = remember(state.lyrics, state.positionMs) {
        state.lyrics.indexOfLast { it.timeMs <= state.positionMs + 300L }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeLyricIndex, showLyrics) {
        if (showLyrics && activeLyricIndex >= 0) {
            listState.animateScrollToItem((activeLyricIndex - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeuButton(onClick = onBack, cornerRadius = 99.dp, modifier = Modifier.size(42.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = FieldnoteColors.TextPrimary)
            }
            Text(
                text = "NOW PLAYING · ${track.source.tag} AUDIO",
                style = MaterialTheme.typography.labelSmall,
                color = FieldnoteColors.TextPrimary
            )
            Box(
                modifier = Modifier
                    .neumorphicPressed(cornerRadius = 99.dp, depth = 2.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(track.qualityTag, style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary)
            }
        }

        // 封面 / 实时滚动歌词切换卡（支持硬件改装台自定义边框、封面与底纹）
        NeuCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .playerViewportFrame(
                        style = appearance.frameStyle,
                        cornerRadius = 18.dp,
                        glowPhase = auroraPhase
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { showLyrics = !showLyrics }
                    .padding(11.dp)
            ) {
                if (!showLyrics) {
                    if (appearance.coverStyle == CoverStyle.VINYL_RECORD) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(FieldnoteColors.SurfaceRecessed),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(0.88f)
                                    .rotate(vinylAngle),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val r = size.minDimension / 2f
                                    drawCircle(color = Color(0xFF141518), radius = r)
                                    // 黑胶同心细纹
                                    for (i in 1..6) {
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.055f),
                                            radius = r * (0.58f + i * 0.062f),
                                            style = Stroke(width = 1.dp.toPx())
                                        )
                                    }
                                    drawCircle(
                                        color = FieldnoteColors.AccentLime.copy(alpha = 0.35f),
                                        radius = r * 0.96f,
                                        style = Stroke(width = 1.2.dp.toPx())
                                    )
                                }
                                AsyncImage(
                                    model = track.coverUrl,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize(0.56f)
                                        .clip(CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(FieldnoteColors.SurfaceRaised)
                                )
                            }
                        }
                    } else if (appearance.coverStyle == CoverStyle.CASSETTE_DECK) {
                        CassetteDeckViewport(
                            title = track.title,
                            subtitle = "${track.source.tag} AUDIO · C-90",
                            progress = progress,
                            reelAngle = vinylAngle,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (appearance.coverStyle == CoverStyle.TRANSPARENT_CD) {
                        TransparentCdViewport(
                            coverUrl = track.coverUrl,
                            title = track.title,
                            discAngle = vinylAngle,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (appearance.coverStyle == CoverStyle.FIELD_POLAROID) {
                        FieldPolaroidViewport(
                            coverUrl = track.coverUrl,
                            title = track.title,
                            metaTag = "${track.source.tag} · ${track.sourceId}",
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AsyncImage(
                            model = track.coverUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    // 微提示：点封面看词（相纸模式自动移至照片右上角，绝不遮挡底部 FIELDNOTE 铭牌）
                    val isPolaroid = appearance.coverStyle == CoverStyle.FIELD_POLAROID
                    Box(
                        modifier = Modifier
                            .align(if (isPolaroid) Alignment.TopEnd else Alignment.BottomEnd)
                            .padding(if (isPolaroid) 16.dp else 8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(FieldnoteColors.Charcoal.copy(alpha = 0.78f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (state.lyrics.isNotEmpty()) "词 · 点击切换" else "词",
                            style = MaterialTheme.typography.labelSmall,
                            color = FieldnoteColors.ShadowLight
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FieldnoteColors.SurfaceRaised)
                            .lyricPatternBackground(appearance.lyricBgStyle)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (state.lyrics.isEmpty()) {
                            Text(
                                text = "暂无同步歌词\n（点击此处返回封面）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FieldnoteColors.TextTertiary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 36.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                itemsIndexed(state.lyrics) { idx, line ->
                                    val isCurrent = idx == activeLyricIndex
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = if (isCurrent) 16.sp else 13.sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (isCurrent) FieldnoteColors.TextPrimary else FieldnoteColors.TextTertiary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onSeekTo(line.timeMs) }
                                            .padding(vertical = 3.dp, horizontal = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (!showLyrics && activeLyricIndex >= 0) {
                    state.lyrics[activeLyricIndex].text
                } else {
                    "${track.artist} · ${track.sourceId}"
                },
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            WaveformBar(
                progress = progress,
                seedKey = track.id,
                isPlaying = state.isPlaying,
                progressStyle = appearance.progressStyle,
                onSeekFraction = { frac -> onSeekTo((state.durationMs * frac).toLong()) }
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatMillis(state.positionMs), style = MaterialTheme.typography.labelMedium)
                Text(formatMillis(state.durationMs), style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeuButton(onClick = onCycleLoop, cornerRadius = 99.dp, modifier = Modifier.size(44.dp)) {
                val icon = when (state.loopMode) {
                    LoopMode.SINGLE -> Icons.Rounded.RepeatOne
                    LoopMode.SHUFFLE -> Icons.Rounded.Shuffle
                    LoopMode.LIST -> Icons.Rounded.Repeat
                }
                Icon(icon, contentDescription = state.loopMode.label, tint = FieldnoteColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
            NeuButton(onClick = onPrevious, cornerRadius = 99.dp, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = FieldnoteColors.TextPrimary, modifier = Modifier.size(26.dp))
            }
            NeuButton(
                onClick = onTogglePlayPause,
                isCharcoal = true,
                cornerRadius = 99.dp,
                modifier = Modifier
                    .size(72.dp)
                    .auroraRingGlow(phase = auroraPhase, alpha = auroraAlpha)
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = FieldnoteColors.ShadowLight,
                    modifier = Modifier.size(34.dp)
                )
            }
            NeuButton(onClick = onNext, cornerRadius = 99.dp, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = FieldnoteColors.TextPrimary, modifier = Modifier.size(26.dp))
            }
            NeuButton(onClick = onOpenQueue, cornerRadius = 99.dp, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.QueueMusic, contentDescription = "目录", tint = FieldnoteColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeuButton(onClick = { showLyrics = !showLyrics }, isCharcoal = showLyrics, cornerRadius = 99.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                Text(
                    if (showLyrics) "看封面" else "歌词",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showLyrics) FieldnoteColors.ShadowLight else FieldnoteColors.TextPrimary
                )
            }
            NeuButton(onClick = onOpenDeskMode, cornerRadius = 99.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                Text("桌搭模式", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary)
            }
            NeuButton(onClick = onFastForward15s, cornerRadius = 99.dp, modifier = Modifier.weight(1f).height(38.dp)) {
                Text("+15s", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary)
            }
            NeuButton(onClick = onOpenQueue, cornerRadius = 99.dp, modifier = Modifier.weight(1.1f).height(38.dp)) {
                Text("目录 (${state.queue.size})", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary)
            }
        }
    }
}


@Composable
fun CassetteDeckViewport(
    title: String,
    subtitle: String,
    progress: Float,
    reelAngle: Float,
    modifier: Modifier = Modifier
) {
    val accent = FieldnoteColors.AccentLime
    val isDark = FieldnoteColors.IsDark
    val shellBg = if (isDark) Color(0xFF1A1C20) else Color(0xFF2B2E33)
    val labelBg = if (isDark) Color(0xFF282B30) else Color(0xFFF3EFE6)
    val labelText = if (isDark) Color(0xFFF0EDE8) else Color(0xFF1E1D1B)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(shellBg)
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部磁带贴纸标签区
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(labelBg)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SIDE A · $subtitle",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                    Text(
                        text = "TYPE II · CrO2",
                        style = MaterialTheme.typography.labelSmall,
                        color = labelText.copy(alpha = 0.55f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = labelText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 中央透明磁带舱 + 双齿轮卷轴
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF101215)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    val cy = size.height / 2f
                    val leftX = size.width * 0.27f
                    val rightX = size.width * 0.73f
                    val maxTapeR = (size.minDimension * 0.44f)
                    val hubR = maxTapeR * 0.42f

                    // 随播放进度变化的左右磁带卷厚度
                    val p = progress.coerceIn(0f, 1f)
                    val leftTapeR = hubR + (maxTapeR - hubR) * (1f - p * 0.72f)
                    val rightTapeR = hubR + (maxTapeR - hubR) * (0.28f + p * 0.72f)

                    // 磁带暗褐卷盘
                    drawCircle(color = Color(0xFF2A2420), radius = leftTapeR, center = androidx.compose.ui.geometry.Offset(leftX, cy))
                    drawCircle(color = Color(0xFF2A2420), radius = rightTapeR, center = androidx.compose.ui.geometry.Offset(rightX, cy))

                    // 透明观测窗中心连线
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = androidx.compose.ui.geometry.Offset(leftX, cy),
                        end = androidx.compose.ui.geometry.Offset(rightX, cy),
                        strokeWidth = 2.dp.toPx()
                    )

                    // 绘制双旋转齿轮轴
                    listOf(leftX, rightX).forEach { cx ->
                        drawCircle(
                            color = Color(0xFFE6E8EC),
                            radius = hubR,
                            center = androidx.compose.ui.geometry.Offset(cx, cy),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = Color(0xFF181A1E),
                            radius = hubR * 0.78f,
                            center = androidx.compose.ui.geometry.Offset(cx, cy)
                        )
                        // 6 颗齿轮棘齿随 reelAngle 旋转
                        for (i in 0 until 6) {
                            val rad = Math.toRadians((reelAngle + i * 60f).toDouble())
                            val x1 = cx + (kotlin.math.cos(rad) * hubR * 0.32f).toFloat()
                            val y1 = cy + (kotlin.math.sin(rad) * hubR * 0.32f).toFloat()
                            val x2 = cx + (kotlin.math.cos(rad) * hubR * 0.78f).toFloat()
                            val y2 = cy + (kotlin.math.sin(rad) * hubR * 0.78f).toFloat()
                            drawLine(
                                color = if (i == 0) accent else Color.White.copy(alpha = 0.75f),
                                start = androidx.compose.ui.geometry.Offset(x1, y1),
                                end = androidx.compose.ui.geometry.Offset(x2, y2),
                                strokeWidth = 2.2.dp.toPx()
                            )
                        }
                    }
                }
            }

            // 底部磁头梯形机械槽
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
                Text("FIELDNOTE DECK · HI-BIAS", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.45f))
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent.copy(alpha = 0.85f)))
            }
        }
    }
}


@Composable
fun TransparentCdViewport(
    coverUrl: String,
    title: String,
    discAngle: Float,
    modifier: Modifier = Modifier
) {
    val accent = FieldnoteColors.AccentLime
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(FieldnoteColors.SurfaceRecessed),
        contentAlignment = Alignment.Center
    ) {
        // 透明 CD 机舱底盘标记
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.46f
            drawCircle(
                color = FieldnoteColors.TextTertiary.copy(alpha = 0.14f),
                radius = r,
                style = Stroke(width = 1.dp.toPx())
            )
            // 激光读取头导轨
            drawLine(
                color = FieldnoteColors.TextTertiary.copy(alpha = 0.18f),
                start = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.5f),
                end = androidx.compose.ui.geometry.Offset(size.width * 0.86f, size.height * 0.86f),
                strokeWidth = 3.dp.toPx()
            )
        }

        // 旋转光盘主体
        Box(
            modifier = Modifier
                .fillMaxSize(0.86f)
                .rotate(discAngle),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
            // 激光彩虹折射光膜 + 透明塑料内圈
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x3838E8D5),
                            Color(0x33FFFFFF),
                            Color(0x339D7BFF),
                            Color.Transparent,
                            Color(0x2E38E8D5),
                            Color(0x2CFFFFFF),
                            Color.Transparent
                        )
                    ),
                    radius = r
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = r - 1.dp.toPx(),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                // 半透明亚克力内圈
                drawCircle(color = Color(0x88E8EEF2), radius = r * 0.28f)
                drawCircle(color = Color.White.copy(alpha = 0.6f), radius = r * 0.28f, style = Stroke(width = 1.dp.toPx()))
                // 中心主轴孔
                drawCircle(color = FieldnoteColors.SurfaceRaised, radius = r * 0.13f)
                drawCircle(color = accent.copy(alpha = 0.85f), radius = r * 0.13f, style = Stroke(width = 1.4.dp.toPx()))
            }
        }
    }
}

@Composable
fun FieldPolaroidViewport(
    coverUrl: String,
    title: String,
    metaTag: String,
    modifier: Modifier = Modifier
) {
    val paperBg = if (FieldnoteColors.IsDark) Color(0xFF282D34) else Color(0xFFFBFBF8)
    val inkColor = if (FieldnoteColors.IsDark) Color(0xFFD5DCE4) else Color(0xFF3E454E)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(paperBg)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        AsyncImage(
            model = coverUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = metaTag,
                style = MaterialTheme.typography.labelSmall,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "FIELDNOTE",
                style = MaterialTheme.typography.labelSmall,
                color = FieldnoteColors.AccentLime
            )
        }
    }
}
