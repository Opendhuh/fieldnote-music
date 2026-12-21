package com.fieldnote.music.core.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.progressSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.prefs.ProgressStyle
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.neumorphicPressed
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private data class MicroParticle(
    var t: Float,              // 0f (left start vertical line) -> 1f (glowing dot)
    val startYFrac: Float,     // -1f..1f random vertical spawn position along start curtain
    val speed: Float,
    val radiusDp: Float,       // 0.6dp..1.35dp sci-fi stardust micro size
    val color: Color,
    val waveFreq: Float,
    val wavePhase: Float
)

private data class OscPulse(
    var headFrac: Float,       // 0f (left) -> 1f (reaches cursorX)
    val speed: Float,          // travel speed per frame
    val peaks: Int,            // 1..3 sharp peaks in this transient burst
    val amplitude: Float,      // 0.48f..0.95f random height
    val widthFrac: Float,      // burst envelope width
    val polarity: Float        // +1f or -1f initial spike direction
)

@Composable
fun WaveformBar(
    progress: Float,
    seedKey: String,
    isPlaying: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    barCount: Int = 52,
    progressStyle: ProgressStyle = ProgressStyle.WAVEFORM,
    transparentBg: Boolean = false,
    followProgress: Boolean = false,
    onScrubFraction: (Float?) -> Unit = {}
) {
    val amplitudes = remember(seedKey, barCount) {
        val hash = seedKey.hashCode()
        List(barCount) { idx ->
            val v = abs((hash * (idx + 7) * 31) % 100) / 100f
            0.22f + v * 0.72f
        }
    }

    val reduce = FieldnoteColors.ReduceMotion
    val moving = isPlaying && !reduce
    val framework = FieldnoteColors.FrameworkId
    val seek by rememberUpdatedState(onSeekFraction)
    var preview by remember(seedKey) { mutableStateOf<Float?>(null) }
    val gesture = remember(seedKey) { SeekGesture() }
    val onPreview by rememberUpdatedState(onScrubFraction)
    val drag: (Float?) -> Unit = { fraction ->
        preview = fraction
        onPreview(fraction)
    }
    val smoothProgress by key(seedKey) { animateFloatAsState(
        targetValue = (preview ?: progress).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (reduce || preview != null) 0 else 120, easing = LinearEasing),
        label = "waveProgress"
    ) }

    val usePulse = if (followProgress) {
        when (framework) {
            "alloy", "paper", "ice", "scope", "neu", "brutal" -> false
            else -> true
        }
    } else progressStyle != ProgressStyle.CALIPER && progressStyle != ProgressStyle.OSCILLOSCOPE
    val pulsePhase by if (moving && usePulse) rememberInfiniteTransition(label = "wavePulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulsePhase"
    ) else remember { mutableFloatStateOf(0f) }

    // 科幻星尘微粒池（AURORA_LIQUID）+ 示波器瞬态脉冲池（OSCILLOSCOPE）
    val particles = remember(seedKey) { mutableStateListOf<MicroParticle>() }
    val oscPulses = remember(seedKey) { mutableStateListOf<OscPulse>() }
    var oscImpactGlow by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val view = LocalView.current
    var lastHapticTick by remember { mutableIntStateOf(-1) }
    val darkStage = transparentBg || (!followProgress && progressStyle == ProgressStyle.AURORA_LIQUID)
    val base = if (darkStage) FieldnoteColors.AccentLime else FieldnoteColors.AccentInk
    val accentColor = when {
        followProgress && framework == "brutal" && !darkStage && !FieldnoteColors.IsDark &&
            Color(FieldnoteColors.Framework.accent.hex) == FieldnoteColors.AccentLime -> Color(0xffdfff37)
        darkStage && base.luminance() < .23f -> lerp(base, Color.White, .48f)
        else -> base
    }
    val ink = if (darkStage) Color.White else FieldnoteColors.TextPrimary
    val idle = ink.copy(alpha = if (darkStage) .47f else .33f)
    val glowSec = FieldnoteColors.GlowSecondary
    val glowTer = FieldnoteColors.GlowTertiary

    LaunchedEffect(progressStyle, followProgress, moving, seedKey, accentColor) {
        if (followProgress || !moving || progressStyle != ProgressStyle.AURORA_LIQUID) {
            particles.clear()
            return@LaunchedEffect
        }
        val palette = listOf(
            accentColor,
            Color(0xFF7FF58A),
            glowSec,
            glowTer,
            Color(0xFFE8FF9C)
        )
        while (true) {
            val p = preview ?: smoothProgress
            if (p > 0.015f) {
                // 越接近曲尾，起始竖线析出的星尘微粒越密集（10 -> 72 颗超细微粒）
                val targetCount = (10 + (p.toDouble().pow(1.35) * 62).toInt()).coerceAtMost(76)
                if (particles.size < targetCount) {
                    val spawnBatch = if (p > 0.6f) 2 else 1
                    repeat(spawnBatch) {
                        if (particles.size < targetCount && Random.nextFloat() < (0.45f + p * 0.5f)) {
                            particles.add(
                                MicroParticle(
                                    t = Random.nextFloat() * 0.04f,
                                    startYFrac = Random.nextFloat() * 2f - 1f,
                                    speed = 0.009f + Random.nextFloat() * 0.015f,
                                    radiusDp = 0.62f + Random.nextFloat() * 0.72f,
                                    color = palette[Random.nextInt(palette.size)],
                                    waveFreq = 1.6f + Random.nextFloat() * 2.4f,
                                    wavePhase = Random.nextFloat() * (2f * PI.toFloat())
                                )
                            )
                        }
                    }
                }
                val iter = particles.listIterator()
                while (iter.hasNext()) {
                    val pt = iter.next()
                    // 靠近黄点时受“磁力引力”微微加速收束
                    pt.t += pt.speed * (0.65f + pt.t * 1.35f)
                    if (pt.t >= 1f) {
                        iter.remove()
                    }
                }
                frameTick++
            }
            kotlinx.coroutines.delay(16L)
        }
    }

    // 示波器瞬态脉冲驱动：每隔 1.8~3.2 秒随机发射一簇 1~3 峰的仪器脉冲，抵达焦点时触发吸收微光
    LaunchedEffect(progressStyle, followProgress, moving, seedKey, accentColor) {
        if (followProgress || !moving || progressStyle != ProgressStyle.OSCILLOSCOPE) {
            oscPulses.clear()
            oscImpactGlow = 0f
            return@LaunchedEffect
        }
        var cooldownMs = 350L
        while (true) {
            val p = preview ?: smoothProgress
            if (p > 0.03f) {
                cooldownMs -= 16L
                if (cooldownMs <= 0L) {
                    val peaks = Random.nextInt(1, 4) // 1..3 个尖锐波峰
                    oscPulses.add(
                        OscPulse(
                            headFrac = -0.10f,
                            speed = 0.014f + Random.nextFloat() * 0.008f,
                            peaks = peaks,
                            amplitude = 0.48f + Random.nextFloat() * 0.48f,
                            widthFrac = 0.045f + peaks * 0.022f,
                            polarity = if (Random.nextBoolean()) 1f else -1f
                        )
                    )
                    cooldownMs = Random.nextLong(1750L, 3250L)
                }

                val iter = oscPulses.listIterator()
                while (iter.hasNext()) {
                    val pulse = iter.next()
                    val prev = pulse.headFrac
                    pulse.headFrac += pulse.speed
                    if (prev < 1.0f && pulse.headFrac >= 1.0f) {
                        oscImpactGlow = 1.0f
                    }
                    if (pulse.headFrac > 1.24f) {
                        iter.remove()
                    }
                }
                if (oscImpactGlow > 0.005f) {
                    oscImpactGlow = (oscImpactGlow - 0.032f).coerceAtLeast(0f)
                }
                frameTick++
            } else if (oscImpactGlow > 0f) {
                oscImpactGlow = (oscImpactGlow - 0.04f).coerceAtLeast(0f)
                frameTick++
            }
            kotlinx.coroutines.delay(16L)
        }
    }

    val isDarkLiquid = !followProgress && progressStyle == ProgressStyle.AURORA_LIQUID
    val container = when {
        transparentBg -> modifier
        isDarkLiquid -> modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF16181C))
        framework == "dark" -> modifier.neumorphicPressed(cornerRadius = 12.dp, depth = 3.dp)
        else -> modifier
    }
    Box(
        modifier = container.fillMaxWidth().height(52.dp)
            .padding(horizontal = if (isDarkLiquid) 10.dp else 4.dp)
            .progressSemantics((preview ?: progress).coerceIn(0f, 1f))
            .semantics {
                contentDescription = "播放进度"
                setProgress { value ->
                    seek(value.coerceIn(0f, 1f))
                    true
                }
            }
            .pointerInput(seedKey) {
                detectTapGestures { offset ->
                    if (FieldnoteColors.HapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    seek((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
            .pointerInput(seedKey) {
                detectHorizontalDragGestures(
                    onDragStart = { lastHapticTick = -1 },
                    onDragCancel = { gesture.cancel(drag) },
                    onDragEnd = { gesture.finish(seek, drag) }
                ) { change, _ ->
                    change.consume()
                    gesture.move(change.position.x, size.width, drag)
                    val tick = ((preview ?: 0f) * 40f).toInt()
                    if (tick != lastHapticTick && FieldnoteColors.HapticEnabled) {
                        lastHapticTick = tick
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
            .padding(vertical = 8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width < 4.dp.toPx() || size.height < 4.dp.toPx()) return@Canvas
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            val p = (preview ?: smoothProgress).coerceIn(0f, 1f)
            val cursorX = p * size.width
            if (followProgress) {
                frameworkProgress(framework, p, accentColor, idle, ink, pulsePhase, moving)
                return@Canvas
            }

            when (progressStyle) {
                ProgressStyle.WAVEFORM -> {
                    val slotWidth = size.width / barCount
                    val barWidth = (slotWidth * 0.46f).coerceAtLeast(2.4f)

                    amplitudes.forEachIndexed { idx, baseAmp ->
                        val centerX = idx * slotWidth + slotWidth / 2f
                        val distToCursor = abs(centerX - cursorX)
                        val nearCursorFactor = (1f - (distToCursor / (slotWidth * 5f))).coerceIn(0f, 1f)
                        val liveBoost = if (moving && nearCursorFactor > 0f) {
                            val wave = 0.5f + 0.5f * sin(pulsePhase * 2.0 * PI + idx * 0.9).toFloat()
                            wave * 0.22f * nearCursorFactor
                        } else 0f

                        val amp = (baseAmp + liveBoost).coerceIn(0.18f, 0.98f)
                        val barHeight = size.height * amp
                        val topY = (size.height - barHeight) / 2f
                        val leftX = centerX - barWidth / 2f

                        val barColor = if (centerX <= cursorX) {
                            accentColor
                        } else {
                            idle
                        }

                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(leftX, topY),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }

                    drawRoundRect(
                        color = ink,
                        topLeft = Offset((cursorX - 1.5.dp.toPx()).coerceIn(0f, size.width - 3.dp.toPx()), 0f),
                        size = Size(3.dp.toPx(), size.height),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }

                ProgressStyle.PULSE_ENERGY -> {
                    val segments = 28
                    val gap = 3.dp.toPx()
                    val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(3f)
                    val filledCount = (p * segments).toInt()
                    val waveCenter = pulsePhase * (filledCount.coerceAtLeast(1) + 4)

                    for (i in 0 until segments) {
                        val left = i * (segW + gap)
                        val isFilled = i <= filledCount && p > 0.005f
                        val pulseProximity = if (moving && isFilled) {
                            (1f - abs(i - waveCenter) / 4.2f).coerceIn(0f, 1f)
                        } else 0f

                        val baseH = size.height * (0.48f + 0.24f * (i.toFloat() / segments))
                        val segH = (baseH + size.height * 0.24f * pulseProximity).coerceAtMost(size.height)
                        val topY = (size.height - segH) / 2f

                        val color = when {
                            !isFilled -> idle.copy(alpha = 0.55f)
                            pulseProximity > 0.2f -> accentColor
                            else -> {
                                val ratio = i.toFloat() / segments
                                if (ratio > 0.72f) accentColor.copy(alpha = 0.88f)
                                else ink.copy(alpha = 0.85f)
                            }
                        }

                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, topY),
                            size = Size(segW, segH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                }

                ProgressStyle.AURORA_LIQUID -> {
                    val startX = 5.dp.toPx()
                    val trackW = (size.width - startX * 2f).coerceAtLeast(1f)
                    val endX = startX + p * trackW
                    val cy = size.height / 2f
                    val trackH = 4.5.dp.toPx()

                    // 1. 柔和极光背景弥散
                    if (moving) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(glowTer.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(startX + trackW * 0.22f, cy),
                                radius = size.width * 0.35f
                            ),
                            radius = size.width * 0.35f,
                            center = Offset(startX + trackW * 0.22f, cy)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(glowSec.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(endX, cy),
                                radius = size.width * 0.28f
                            ),
                            radius = size.width * 0.28f,
                            center = Offset(endX, cy)
                        )
                    }

                    // 2. 玻璃凹槽底轨
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.12f),
                        topLeft = Offset(startX, cy - trackH / 2f),
                        size = Size(trackW, trackH),
                        cornerRadius = CornerRadius(99f, 99f)
                    )

                    // 3. 起始竖线光幕（粒子从此竖线的随机高度析出）
                    val curtainTop = 3.dp.toPx()
                    val curtainBottom = size.height - 3.dp.toPx()
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                glowTer.copy(alpha = if (moving) 0.72f else 0.32f),
                                glowSec.copy(alpha = if (moving) 0.85f else 0.36f),
                                Color.Transparent
                            ),
                            startY = curtainTop,
                            endY = curtainBottom
                        ),
                        start = Offset(startX, curtainTop),
                        end = Offset(startX, curtainBottom),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // 4. 液态极光进度条 + 流动液态高光
                    if (endX > startX + 2f) {
                        val fillW = endX - startX
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    glowTer.copy(alpha = 0.88f),
                                    glowSec.copy(alpha = 0.94f),
                                    accentColor
                                ),
                                startX = startX,
                                endX = endX
                            ),
                            topLeft = Offset(startX, cy - trackH / 2f),
                            size = Size(fillW, trackH),
                            cornerRadius = CornerRadius(99f, 99f)
                        )

                        // 内部流光高光段
                        val shimmerPos = startX + (pulsePhase * (fillW + 40.dp.toPx()) - 20.dp.toPx())
                        val sLeft = (shimmerPos - 18.dp.toPx()).coerceIn(startX, endX)
                        val sRight = (shimmerPos + 18.dp.toPx()).coerceIn(startX, endX)
                        if (sRight - sLeft > 2f) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.65f), Color.Transparent),
                                    startX = sLeft,
                                    endX = sRight
                                ),
                                topLeft = Offset(sLeft, cy - trackH / 2f),
                                size = Size(sRight - sLeft, trackH),
                                cornerRadius = CornerRadius(99f, 99f)
                            )
                        }
                    }

                    // 5. 科幻星尘级极光微粒（从起始竖线随机高度出发，带微弱运动光丝，磁力收束至黄点）
                    val maxHalfSpread = (size.height * 0.44f)
                    if (endX > startX + 4f) {
                        particles.forEach { pt ->
                            val t = pt.t.coerceIn(0f, 1f)
                            val prevT = (t - 0.055f).coerceAtLeast(0f)

                            val converge = (1f - t).toDouble().pow(1.48).toFloat()
                            val prevConverge = (1f - prevT).toDouble().pow(1.48).toFloat()

                            val px = startX + t * (endX - startX)
                            val prevX = startX + prevT * (endX - startX)

                            val wobble = sin(t * pt.waveFreq * PI + pt.wavePhase).toFloat() * 1.8.dp.toPx() * converge
                            val prevWobble = sin(prevT * pt.waveFreq * PI + pt.wavePhase).toFloat() * 1.8.dp.toPx() * prevConverge

                            val py = cy + pt.startYFrac * maxHalfSpread * converge + wobble
                            val prevY = cy + pt.startYFrac * maxHalfSpread * prevConverge + prevWobble

                            val fadeIn = (t * 5f).coerceAtMost(1f)
                            val fadeOut = (1f - t.toDouble().pow(4.0).toFloat() * 0.35f)
                            val twinkle = 0.72f + 0.28f * sin(pulsePhase * 6.0 * PI + pt.wavePhase).toFloat()
                            val alpha = (fadeIn * fadeOut * twinkle).coerceIn(0f, 1f)

                            // 极细运动拖尾光丝
                            drawLine(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.Transparent, pt.color.copy(alpha = alpha * 0.55f)),
                                    start = Offset(prevX, prevY),
                                    end = Offset(px, py)
                                ),
                                start = Offset(prevX, prevY),
                                end = Offset(px, py),
                                strokeWidth = (pt.radiusDp * 0.7f).dp.toPx(),
                                cap = StrokeCap.Round
                            )

                            // 微尘核心光点
                            drawCircle(
                                color = pt.color.copy(alpha = alpha),
                                radius = pt.radiusDp.dp.toPx(),
                                center = Offset(px, py)
                            )
                        }
                    }

                    // 6. 唯一发光焦点（黄/强调色光点 + 呼吸光晕）
                    val haloRadius = (10f + p * 5f).dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(endX, cy),
                            radius = haloRadius
                        ),
                        radius = haloRadius,
                        center = Offset(endX, cy)
                    )
                    drawCircle(
                        color = accentColor,
                        radius = 4.6.dp.toPx(),
                        center = Offset(endX, cy)
                    )
                }

                ProgressStyle.CALIPER -> {
                    val cy = size.height * 0.56f
                    val tickCount = 40
                    val step = size.width / tickCount

                    // 精密毫米刻度
                    for (i in 0..tickCount) {
                        val x = i * step
                        val isMajor = i % 5 == 0
                        val tickH = if (isMajor) 11.dp.toPx() else 5.5.dp.toPx()
                        val passed = x <= cursorX
                        drawLine(
                            color = if (passed) ink.copy(alpha = 0.72f)
                            else ink.copy(alpha = 0.45f),
                            start = Offset(x, cy - tickH),
                            end = Offset(x, cy),
                            strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                        )
                    }

                    // 水平导轨 + 进度细线
                    drawLine(
                        color = idle,
                        start = Offset(0f, cy + 4.dp.toPx()),
                        end = Offset(size.width, cy + 4.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = accentColor,
                        start = Offset(0f, cy + 4.dp.toPx()),
                        end = Offset(cursorX, cy + 4.dp.toPx()),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // 锐利游标指针 + 顶端三角标
                    val tri = Path().apply {
                        moveTo(cursorX, 2.dp.toPx())
                        lineTo(cursorX - 4.5.dp.toPx(), -3.dp.toPx())
                        lineTo(cursorX + 4.5.dp.toPx(), -3.dp.toPx())
                        close()
                    }
                    drawPath(tri, color = accentColor)
                    drawLine(
                        color = ink,
                        start = Offset(cursorX, 2.dp.toPx()),
                        end = Offset(cursorX, size.height),
                        strokeWidth = 1.6.dp.toPx()
                    )
                }

                ProgressStyle.OSCILLOSCOPE -> {
                    val cy = size.height / 2f
                    val ampMax = size.height * 0.44f

                    // 示波器精密十字刻度底网
                    drawLine(
                        color = ink.copy(alpha = 0.18f),
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = 0.9.dp.toPx()
                    )
                    for (i in 1..7) {
                        val gx = size.width * (i / 8f)
                        drawLine(
                            color = ink.copy(alpha = 0.13f),
                            start = Offset(gx, 4.dp.toPx()),
                            end = Offset(gx, size.height - 4.dp.toPx()),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }

                    // 未播放段：沉静暗灰水平基线
                    drawLine(
                        color = idle.copy(alpha = 0.62f),
                        start = Offset(cursorX, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // 已播放段：平时为锐利平直发光基线，有瞬态脉冲波包经过时呈尖锐仪器波形
                    if (cursorX > 2f) {
                        val path = Path()
                        val samples = 96
                        for (i in 0..samples) {
                            val frac = i.toFloat() / samples
                            val x = frac * cursorX
                            var disp = 0f
                            for (pulse in oscPulses) {
                                val d = frac - pulse.headFrac
                                val sigma = pulse.widthFrac
                                if (abs(d) < sigma * 3.0f) {
                                    val env = exp(-((d / sigma) * (d / sigma)).toDouble()).toFloat()
                                    val carrier = sin((d / sigma) * pulse.peaks * PI * 1.65).toFloat()
                                    disp += pulse.polarity * pulse.amplitude * env * carrier
                                }
                            }
                            // 靠近两端平滑收口，避免边界突兀折断
                            val edgeFade = (frac * 18f).coerceAtMost(1f) * ((1f - frac) * 18f).coerceAtMost(1f)
                            val y = cy - (disp * edgeFade).coerceIn(-0.98f, 0.98f) * ampMax
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        // 外层荧光余辉
                        drawPath(
                            path = path,
                            color = accentColor.copy(alpha = 0.24f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // 内层锐利示波射线
                        drawPath(
                            path = path,
                            color = accentColor,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // 脉冲抵达焦点时的吸收扩散波纹
                    if (oscImpactGlow > 0.01f) {
                        val rippleR = (4.5f + (1f - oscImpactGlow) * 14f).dp.toPx()
                        drawCircle(
                            color = accentColor.copy(alpha = oscImpactGlow * 0.72f),
                            radius = rippleR,
                            center = Offset(cursorX, cy),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = (1.6f * oscImpactGlow).dp.toPx())
                        )
                    }

                    // 发光焦点（被脉冲击中时瞬间提亮扩容）
                    val haloR = (8.5f + oscImpactGlow * 7.5f).dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.52f + oscImpactGlow * 0.38f), Color.Transparent),
                            center = Offset(cursorX, cy),
                            radius = haloR
                        ),
                        radius = haloR,
                        center = Offset(cursorX, cy)
                    )
                    drawCircle(
                        color = accentColor,
                        radius = (3.4f + oscImpactGlow * 1.1f).dp.toPx(),
                        center = Offset(cursorX, cy)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.65f + oscImpactGlow * 0.35f),
                        radius = 1.5.dp.toPx(),
                        center = Offset(cursorX, cy)
                    )
                }

                ProgressStyle.STAR_TRAIL -> {
                    val cy = size.height / 2f
                    val starCount = 34
                    val step = size.width / (starCount - 1)

                    // 微光星点轨道
                    for (i in 0 until starCount) {
                        val sx = i * step
                        val passed = sx <= cursorX
                        val isMajor = i % 5 == 0
                        val twinkle = if (moving && passed) {
                            0.7f + 0.3f * sin(pulsePhase * 2.0 * PI + i * 0.8).toFloat()
                        } else 1f
                        val r = if (isMajor) 2.1.dp.toPx() else 1.25.dp.toPx()
                        drawCircle(
                            color = if (passed) accentColor.copy(alpha = 0.85f * twinkle)
                            else ink.copy(alpha = 0.35f),
                            radius = r,
                            center = Offset(sx, cy)
                        )
                    }

                    // 进度头极短彗尾
                    val tailStart = (cursorX - 28.dp.toPx()).coerceAtLeast(0f)
                    if (cursorX > tailStart + 2f) {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.9f)),
                                startX = tailStart,
                                endX = cursorX
                            ),
                            start = Offset(tailStart, cy),
                            end = Offset(cursorX, cy),
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // 发光星核
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.6f), Color.Transparent),
                            center = Offset(cursorX, cy),
                            radius = 10.dp.toPx()
                        ),
                        radius = 10.dp.toPx(),
                        center = Offset(cursorX, cy)
                    )
                    drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = Offset(cursorX, cy))
                    drawCircle(color = accentColor, radius = 4.2.dp.toPx(), center = Offset(cursorX, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx()))
                }
            }
        }
    }
}

fun formatMillis(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}
