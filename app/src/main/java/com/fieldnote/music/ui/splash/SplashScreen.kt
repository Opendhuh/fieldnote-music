package com.fieldnote.music.ui.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.R
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    var started by remember { mutableStateOf(false) }
    val accent = FieldnoteColors.AccentLime

    // 柔和微缩景动效 (1.045 -> 1.0)
    val imageScale by animateFloatAsState(
        targetValue = if (started) 1.0f else 1.045f,
        animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
        label = "splashScale"
    )

    // 底部胶囊淡入上浮
    val pillAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 520, delayMillis = 140, easing = FastOutSlowInEasing),
        label = "pillAlpha"
    )
    val pillOffsetY by animateFloatAsState(
        targetValue = if (started) 0f else 18f,
        animationSpec = tween(durationMillis = 560, delayMillis = 140, easing = FastOutSlowInEasing),
        label = "pillOffsetY"
    )

    // 信号灯轻呼吸光晕
    val infinite = rememberInfiniteTransition(label = "splashLed")
    val ledPulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ledPulse"
    )

    LaunchedEffect(Unit) {
        started = true
        delay(1650L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101318))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
    ) {
        // 全屏纯净启动图
        Image(
            painter = painterResource(id = R.drawable.splash_artwork),
            contentDescription = "Fieldnote Launch Artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = imageScale
                    scaleY = imageScale
                }
        )

        // 底部极淡柔和暗角，保证小胶囊清晰通透
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(180.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.55f to Color(0x550C0F14),
                        1.0f to Color(0xB80A0C10)
                    )
                )
        )

        // 底部居中：带主题信号灯的半透小胶囊 · Powered by Gemini
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .graphicsLayer { translationY = pillOffsetY }
                .alpha(pillAlpha)
                .clip(RoundedCornerShape(99.dp))
                .background(Color(0xA614171D))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(99.dp)
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // 跟随当前主题强调色的发光小信号灯
            Canvas(modifier = Modifier.size(10.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.72f * ledPulse), Color.Transparent),
                        center = c,
                        radius = 7.dp.toPx()
                    ),
                    radius = 7.dp.toPx(),
                    center = c
                )
                drawCircle(
                    color = accent,
                    radius = 3.2.dp.toPx(),
                    center = c
                )
            }

            Text(
                text = "Powered by Gemini",
                fontFamily = MonoFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.9.sp,
                color = Color(0xFFF3F6FA)
            )
        }
    }
}
