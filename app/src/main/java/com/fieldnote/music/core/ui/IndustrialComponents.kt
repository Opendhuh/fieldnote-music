package com.fieldnote.music.core.ui

import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors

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
    backgroundColor: Color = FieldnoteColors.SurfaceRaised,
    borderColor: Color = FieldnoteColors.BorderHairline,
    content: @Composable BoxScope.() -> Unit
) {
    if (FieldnoteColors.IsVoid) {
        Box(modifier, content = content)
        return
    }
    val shape = RoundedCornerShape(com.fieldnote.music.core.theme.frameworkRadius(cornerRadius))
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
    val shape = RoundedCornerShape(com.fieldnote.music.core.theme.frameworkRadius(cornerRadius))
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
    backgroundColor: Color = FieldnoteColors.SurfaceRaised,
    borderColor: Color = FieldnoteColors.BorderHairline,
    shadowColor: Color = if (FieldnoteColors.IsDark) Color(0xFF0A0B0D) else Color(0xFFC5CBD3),
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    if (FieldnoteColors.IsVoid) {
        Box(modifier.clickable(interactionSource, indication = null) {
            if (FieldnoteColors.HapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }.drawBehind {
            if (isPressed) drawLine(FieldnoteColors.AccentInk, Offset(0f, size.height - 1f),
                Offset(size.width, size.height - 1f), 1f)
        }, content = content)
        return
    }
    val pressOffset by animateDpAsState(
        targetValue = if (isPressed && !FieldnoteColors.ReduceMotion) 2.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "keyPress"
    )
    val shape = RoundedCornerShape(com.fieldnote.music.core.theme.frameworkRadius(cornerRadius))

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
