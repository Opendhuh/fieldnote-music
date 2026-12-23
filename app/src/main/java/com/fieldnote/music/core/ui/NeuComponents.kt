package com.fieldnote.music.core.ui

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.fieldnote.music.core.theme.frameworkRadius
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.theme.neumorphicRaised

@Composable
fun NeuCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .neumorphicRaised(cornerRadius = cornerRadius)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun NeuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    isCharcoal: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val down by animateFloatAsState(
        if (pressed && !FieldnoteColors.ReduceMotion && !FieldnoteColors.IsVoid) 1f else 0f,
        tween(FieldnoteColors.MotionMs), label = "keyTravel"
    )
    val surfaceModifier = when {
        isCharcoal -> Modifier.neumorphicRaised(
            cornerRadius = cornerRadius,
            elevation = if (pressed) 2.dp else 5.dp,
            backgroundColor = FieldnoteColors.Charcoal
        )
        pressed -> Modifier.neumorphicPressed(cornerRadius = cornerRadius)
        else -> Modifier.neumorphicRaised(cornerRadius = cornerRadius, elevation = 4.dp, blurRadius = 8.dp)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                val travel = when (FieldnoteColors.FrameworkId) {
                    "brutal" -> 2f
                    "alloy", "construct" -> 1.5f
                    else -> 0f
                }
                translationY = travel.dp.toPx() * down
                translationX = if (FieldnoteColors.FrameworkId == "brutal") translationY else 0f
                scaleX = 1f - .025f * down
                scaleY = scaleX
            }
            .then(surfaceModifier)
            .clip(RoundedCornerShape(frameworkRadius(cornerRadius)))
            .clickable(interactionSource = interactionSource, indication = null) {
                if (FieldnoteColors.HapticEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

enum class LedState { ONLINE, OFFLINE, IDLE }

@Composable
fun StatusLed(
    state: LedState,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val color = when (state) {
        LedState.ONLINE -> FieldnoteColors.AccentLime
        LedState.OFFLINE -> FieldnoteColors.AccentCoral
        LedState.IDLE -> FieldnoteColors.LedIdle
    }
    val glow = if (state == LedState.IDLE) 0.dp else 4.dp
    Box(
        modifier = modifier
            .size(size)
            .shadow(elevation = glow, shape = CircleShape, ambientColor = color, spotColor = color)
            .background(color, CircleShape)
    )
}

@Composable
fun StatusLed(
    isOnline: Boolean,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) = StatusLed(
    state = if (isOnline) LedState.ONLINE else LedState.OFFLINE,
    size = size,
    modifier = modifier
)
