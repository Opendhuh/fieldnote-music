package com.fieldnote.music.core.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import android.graphics.BlurMaskFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont

// MK-I 专属硬核色值
val Mk1ScreenBlack = Color(0xFF141517)
val Mk1KeySurface = Color(0xFFF5F6F8)
val Mk1BorderHard = Color(0xFFD1D5DB)
val Mk1LedOrange = Color(0xFFFF6B00)

/**
 * 1. 工业哑光面板（替代原来的新拟物柔光卡片）
 */
@Composable
fun HardwarePanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    backgroundColor: Color = if (FieldnoteColors.IsDark) FieldnoteColors.SurfaceRaised else Mk1KeySurface,
    borderColor: Color = if (FieldnoteColors.IsDark) Color(0x26FFFFFF) else Mk1BorderHard,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape),
        content = content
    )
}

/**
 * 2. 深炭黑嵌入式屏幕（用于首页 ASCII 波浪屏、听歌日历点阵屏）
 */
@Composable
fun EmbeddedScreen(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Mk1ScreenBlack)
            .border(1.dp, Color(0xFF2A2D33), shape),
        content = content
    )
}

/**
 * 3. 带硬投影与按压下沉手感的实体键帽
 */
@Composable
fun TactileKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    backgroundColor: Color = if (FieldnoteColors.IsDark) FieldnoteColors.SurfaceRaised else Mk1KeySurface,
    borderColor: Color = if (FieldnoteColors.IsDark) Color(0x2EFFFFFF) else Mk1BorderHard,
    shadowColor: Color = if (FieldnoteColors.IsDark) Color(0xFF0A0B0D) else Color(0xFFC5CBD3),
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val pressOffset by animateDpAsState(
        targetValue = if (isPressed) 2.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "keyPress"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .padding(bottom = 2.dp)
            .drawBehind {
                if (!isPressed) {
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(0f, 2.dp.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(cornerRadius.toPx())
                    )
                }
            }
            .offset(y = pressOffset)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                if (FieldnoteColors.HapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        content = content
    )
}

/**
 * 4. 发光 LED 指示灯珠（中心高亮 + 边缘溢光）
 */
@Composable
fun LedIndicator(
    color: Color = FieldnoteColors.AccentLime,
    isActive: Boolean = true,
    size: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    val activeColor = if (isActive) color else FieldnoteColors.LedIdle
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                if (isActive) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeColor.copy(alpha = 0.65f),
                                Color.Transparent
                            ),
                            radius = this.size.maxDimension * 1.4f
                        ),
                        radius = this.size.maxDimension * 1.4f
                    )
                }
            }
            .clip(CircleShape)
            .background(
                if (isActive) {
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.85f), activeColor)
                    )
                } else {
                    Brush.radialGradient(colors = listOf(activeColor, activeColor))
                }
            )
    )
}

/**
 * 5. MK-I 底部 4 档流光滑轨导航栏
 */
data class Mk1TabItem(
    val label: String,
    val code: String
)

@Composable
fun Mk1BottomTabSlider(
    tabs: List<Mk1TabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isDark = FieldnoteColors.IsDark
    val trackShape = RoundedCornerShape(14.dp)
    val thumbShape = RoundedCornerShape(10.dp)

    // 酸橙绿 -> 暖柠绿 -> 暖琥珀 -> 纯暖橙（从左到右逐级升温）
    val tabGlowColors = listOf(
        FieldnoteColors.AccentLime, // 0 曲库：酸橙绿
        Color(0xFFD6F028),          // 1 日历：暖柠绿
        Color(0xFFFFB020),          // 2 账号：暖琥珀
        Mk1LedOrange                // 3 设置：纯暖橙
    )
    // 浅色主题下稍微压深一点的英文副标色，保证白底上清晰锐利
    val lightCodeColors = listOf(
        Color(0xFF557A00),
        Color(0xFF7B8C00),
        Color(0xFFC27800),
        Color(0xFFD95300)
    )

    val safeIndex = selectedIndex.coerceIn(0, tabGlowColors.lastIndex)
    val glowColor by animateColorAsState(
        targetValue = tabGlowColors[safeIndex],
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "glowColor"
    )
    val activeCodeColor by animateColorAsState(
        targetValue = if (isDark) tabGlowColors[safeIndex] else lightCodeColors[safeIndex],
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "activeCodeColor"
    )

    // 跟随深浅主题切换纯黑 / 纯白硬件材质
    val trackBgColor = if (isDark) Color(0xFF0E0F12) else Color(0xFFE0E4EA)
    val trackBorderColor = if (isDark) Color(0xFF262930) else Color(0xFFCBD1DA)
    val thumbBrush = if (isDark) {
        Brush.linearGradient(
            0.0f to Color(0xFF343942).copy(alpha = 0.88f),
            0.5f to Color(0xFF22252C).copy(alpha = 0.92f),
            1.0f to Color(0xFF1A1C21).copy(alpha = 0.96f)
        )
    } else {
        Brush.linearGradient(
            0.0f to Color(0xFFFFFFFF),
            0.6f to Color(0xFFF6F8FA),
            1.0f to Color(0xFFECEFF4)
        )
    }
    val thumbBorderBrush = if (isDark) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.28f),
            1.0f to Color.White.copy(alpha = 0.05f)
        )
    } else {
        Brush.verticalGradient(
            0.0f to Color.White,
            1.0f to Color(0xFFCFD5DF)
        )
    }
    val activeLabelColor = if (isDark) Color.White else Color(0xFF18191B)
    val idleDotColor = if (isDark) Color(0xFF3A3F48) else Color(0xFFB4BCC8)

    var trackWidthPx by remember { mutableIntStateOf(0) }
    val tabWidthDp = with(density) {
        if (tabs.isNotEmpty() && trackWidthPx > 0) (trackWidthPx / tabs.size).toDp() else 0.dp
    }
    val indicatorOffset by animateDpAsState(
        targetValue = tabWidthDp * selectedIndex,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tabSlide"
    )

    // 4 个页面精准对应 4 条边中心，每次切页自动计算最短路径（比如 0 <-> 3 直接转 90° 拐角）
    var targetArcProgress by remember { mutableFloatStateOf(-0.12f + selectedIndex * 0.25f) }
    LaunchedEffect(selectedIndex) {
        val desiredMod = (((-0.12f + selectedIndex * 0.25f) % 1f) + 1f) % 1f
        val currentMod = ((targetArcProgress % 1f) + 1f) % 1f
        var delta = desiredMod - currentMod
        if (delta > 0.5f) delta -= 1f
        if (delta < -0.5f) delta += 1f
        targetArcProgress += delta
    }
    val arcCenterProgress by animateFloatAsState(
        targetValue = targetArcProgress,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "arcCenterProgress"
    )

    // 外层深陷凹槽
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(trackShape)
            .background(trackBgColor)
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = if (isDark) 0.65f else 0.10f),
                    0.3f to Color.Transparent,
                    1.0f to Color.White.copy(alpha = if (isDark) 0.04f else 0.55f)
                )
            )
            .border(1.dp, trackBorderColor, trackShape)
            .padding(5.dp)
            .onSizeChanged { trackWidthPx = it.width }
    ) {
        // 滑动的纯黑 / 纯白磨砂键帽 + 单侧流转光带
        if (tabWidthDp > 0.dp) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidthDp)
                    .fillMaxHeight()
                    .drawBehind {
                        val radiusPx = 10.dp.toPx()
                        val rectPath = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = 0f,
                                    top = 0f,
                                    right = size.width,
                                    bottom = size.height,
                                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                                )
                            )
                        }

                        val pm = PathMeasure()
                        pm.setPath(rectPath, false)
                        val totalLen = pm.length
                        val arcFraction = 0.26f
                        val arcLen = totalLen * arcFraction
                        val startFrac = ((arcCenterProgress - arcFraction / 2f) % 1f + 1f) % 1f
                        val startDist = startFrac * totalLen
                        val endDist = startDist + arcLen

                        val arcPath = Path()
                        if (endDist <= totalLen) {
                            pm.getSegment(startDist, endDist, arcPath, true)
                        } else {
                            pm.getSegment(startDist, totalLen, arcPath, true)
                            pm.getSegment(0f, endDist - totalLen, arcPath, true)
                        }

                        // 1. 仅在光带这一侧散发柔和霓虹溢光
                        drawIntoCanvas { canvas ->
                            val outerGlow = android.graphics.Paint().apply {
                                isAntiAlias = true
                                style = android.graphics.Paint.Style.STROKE
                                strokeCap = android.graphics.Paint.Cap.ROUND
                                strokeWidth = 8.dp.toPx()
                                color = glowColor.copy(alpha = if (isDark) 0.85f else 0.72f).toArgb()
                                maskFilter = BlurMaskFilter(12.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                            }
                            canvas.nativeCanvas.drawPath(arcPath.asAndroidPath(), outerGlow)
                        }

                        // 2. 彩色外层光管 + 高亮白芯灯丝
                        drawPath(
                            path = arcPath,
                            color = glowColor,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = arcPath,
                            color = Color.White.copy(alpha = 0.95f),
                            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    .clip(thumbShape)
                    // 3. 键帽本体
                    .background(thumbBrush)
                    // 4. 键帽内部受光面反光（精准跟随光带中心移动）
                    .drawBehind {
                        val radiusPx = 10.dp.toPx()
                        val rectPath = Path().apply {
                            addRoundRect(
                                RoundRect(0f, 0f, size.width, size.height, CornerRadius(radiusPx))
                            )
                        }
                        val pm = PathMeasure()
                        pm.setPath(rectPath, false)
                        val centerFrac = ((arcCenterProgress % 1f) + 1f) % 1f
                        val lightCenter = pm.getPosition(centerFrac * pm.length)

                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = if (isDark) 0.36f else 0.28f),
                                    glowColor.copy(alpha = 0.06f),
                                    Color.Transparent
                                ),
                                center = lightCenter,
                                radius = size.width * 0.85f
                            )
                        )
                    }
                    .border(
                        width = 0.8.dp,
                        brush = thumbBorderBrush,
                        shape = thumbShape
                    )
            )
        }

        // 4 个档位：未选中只留极简盲点，滑块到达时文字淡入点亮
        Row(modifier = Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                val active = index == selectedIndex
                val textAlpha by animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = tween(
                        durationMillis = if (active) 280 else 140,
                        delayMillis = if (active) 90 else 0
                    ),
                    label = "tabTextAlpha"
                )
                val dotAlpha by animateFloatAsState(
                    targetValue = if (active) 0f else 1f,
                    animationSpec = tween(durationMillis = 180),
                    label = "tabDotAlpha"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!active) {
                                if (FieldnoteColors.HapticEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelect(index)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // 未选中时的极简机械刻度点
                    Box(
                        modifier = Modifier
                            .alpha(dotAlpha)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(idleDotColor)
                    )

                    // 滑块到位后淡入的文字
                    Column(
                        modifier = Modifier.alpha(textAlpha),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = tab.label,
                            fontFamily = SansFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = activeLabelColor
                        )
                        Text(
                            text = tab.code,
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp,
                            color = activeCodeColor
                        )
                    }
                }
            }
        }
    }
}