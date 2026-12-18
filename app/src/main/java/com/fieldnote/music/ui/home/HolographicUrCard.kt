package com.fieldnote.music.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
import com.fieldnote.music.core.ui.LedIndicator
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Lime = Color(0xFFC6FF00)
private val Pink = Color(0xFFFF2A85)
private val Cyan = Color(0xFF00F0FF)
private val Gold = Color(0xFFD4AF37)
private val Violet = Color(0xFFB537F2)
private val Gunmetal = Color(0xFF16181C)
private val CardShape = RoundedCornerShape(16.dp)
private val WindowShape = RoundedCornerShape(10.dp)
private val LabelShape = GenericShape { size, _ ->
    val cut = size.height * 0.24f
    moveTo(cut, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - cut, size.height)
    lineTo(0f, size.height)
    close()
}
private val CardDate = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT)

private enum class Foil(val accent: Color, val border: Brush, val tag: Brush) {
    DAILY(
        Lime,
        Brush.linearGradient(listOf(Gold, Lime, Cyan, Gold)),
        Brush.horizontalGradient(listOf(Color(0xFFFFDB69), Lime, Color(0xFF77F9DD)))
    ),
    PULSE(
        Pink,
        Brush.linearGradient(listOf(Pink, Violet, Cyan, Color(0xFFFF9900))),
        Brush.horizontalGradient(listOf(Color(0xFFFF589B), Color(0xFFE9A7FF), Color(0xFF7DEFFF)))
    )
}

@Composable
fun HolographicUrCards(
    date: LocalDate,
    dailyCount: Int?,
    dailyLoading: Boolean,
    pulseLoading: Boolean,
    pulseCount: Int?,
    onDaily: () -> Unit,
    onPulse: () -> Unit
) {
    val tilt = rememberTiltState()
    val dateCode = remember(date) { date.format(CardDate) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = (maxWidth - 12.dp) / 2
        val scale = LocalDensity.current.fontScale
        val height = maxOf(width / 0.91f, 52.dp + 94.dp * scale)
        val textWidth = width / scale
        Row(Modifier.height(height), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HolographicUrCard(
                Foil.DAILY, dateCode, dailyCount, dailyLoading, textWidth, tilt, onDaily,
                Modifier.weight(1f)
            )
            HolographicUrCard(
                Foil.PULSE, dateCode, pulseCount, pulseLoading, textWidth, tilt, onPulse,
                Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HolographicUrCard(
    foil: Foil,
    dateCode: String,
    count: Int?,
    loading: Boolean,
    textWidth: Dp,
    tilt: State<Offset>,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val daily = foil == Foil.DAILY
    val compact = textWidth < 155.dp
    val haptic = LocalHapticFeedback.current
    val ledAlpha = if (loading) {
        rememberInfiniteTransition(label = "UR sync").animateFloat(
            0.2f, 1f, infiniteRepeatable(tween(400), RepeatMode.Reverse), label = "Sync LED"
        )
    } else null
    val status = when {
        loading -> "SYNCING..."
        daily && count != null -> "SYNCED · $count TRK"
        daily -> "READY TO SYNC"
        count != null -> if (compact) "PULSE · $count TRK" else "PULSE ACTIVE · $count TRK"
        compact -> "AUTO GENERATE"
        else -> "PULSE ACTIVE · AUTO GENERATE"
    }

    Column(
        modifier.fillMaxHeight()
            .clip(CardShape)
            .background(Gunmetal)
            .border(1.5.dp, foil.border, CardShape)
            .clickable(enabled = !loading, role = Role.Button) {
                if (FieldnoteColors.HapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .drawWithContent {
                drawContent()
                val light = tilt.value
                val origin = center + Offset(size.width * light.x + size.height * 0.3f * light.y, 0f)
                val diagonal = Offset(size.width * 0.32f, size.width * 0.14f)
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.32f to foil.accent.copy(alpha = 0.04f),
                        0.49f to Color.White.copy(alpha = 0.16f),
                        0.56f to Cyan.copy(alpha = 0.07f),
                        1f to Color.Transparent,
                        start = origin - diagonal, end = origin + diagonal
                    )
                )
            }
            .padding(if (compact) 9.dp else 11.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "UR // ${foil.name}",
                modifier = Modifier.background(foil.tag, LabelShape).padding(horizontal = 6.dp, vertical = 2.dp),
                color = Color(0xFF111419), fontStyle = FontStyle.Italic, fontWeight = FontWeight.ExtraBold,
                fontFamily = MonoFont, fontSize = if (compact) 8.sp else 9.sp,
                lineHeight = 11.sp, maxLines = 1
            )
            if (textWidth >= 126.dp) {
                val number = if (daily) dateCode.replace('/', '-') else "002"
                Text(
                    if (compact) number else "No. $number",
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    fontFamily = MonoFont, color = Color(0xFFB3B7C0), fontSize = 9.sp, lineHeight = 11.sp,
                    letterSpacing = 0.sp, maxLines = 1
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            LedIndicator(foil.accent, size = 6.dp, modifier = Modifier.graphicsLayer {
                alpha = ledAlpha?.value ?: 1f
            })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (daily) "网易云日推" else "心动模式",
                    fontFamily = SansFont, color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 15.sp else 16.sp, lineHeight = 20.sp, maxLines = 1
                )
                Text(
                    if (!daily) "NCM HEARTBEAT" else if (textWidth < 130.dp) "NCM · $dateCode" else "NCM DAILY",
                    fontFamily = MonoFont, fontSize = 10.sp, lineHeight = 13.sp,
                    color = Color(0xFF8E9299), maxLines = 1
                )
            }
            if (daily && textWidth >= 130.dp) {
                Text(
                    dateCode,
                    modifier = Modifier.border(1.dp, Lime.copy(alpha = 0.32f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    fontFamily = MonoFont, color = Lime, fontSize = 9.sp, lineHeight = 11.sp,
                    maxLines = 1
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(WindowShape)
                .background(Color(0xFF090B11))
                .border(1.dp, Color.White.copy(alpha = 0.12f), WindowShape)
        ) {
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                if (daily) drawRecord() else drawPulse()
            }
            if (daily) {
                Text(
                    if (count == null) "LIMITED EDITION" else "LIMITED EDITION // SYNCED",
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                        .background(Color(0xED101519), RoundedCornerShape(2.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    fontFamily = MonoFont, fontWeight = FontWeight.Bold,
                    color = Color(0xFFE9F9C0), fontSize = 7.sp, lineHeight = 9.sp, maxLines = 1
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(4.dp).background(foil.accent, RoundedCornerShape(50)))
            Text(
                status, color = if (daily) Lime else Color(0xFFFF78B5),
                fontFamily = MonoFont, fontSize = if (compact || status.length > 23) 8.sp else 9.sp,
                lineHeight = 11.sp, letterSpacing = if (status.length > 23) (-0.4).sp else 0.sp,
                maxLines = 1
            )
        }
    }
}

private fun DrawScope.drawRecord() {
    val hub = Offset(center.x, size.height * 0.46f)
    val radius = size.minDimension * 0.415f
    if (radius <= 0f) return
    drawRect(Brush.radialGradient(listOf(Color(0xFF314031), Color.Transparent), hub, size.width * 0.63f))
    val paint = Brush.horizontalGradient(listOf(Gold, Lime, Cyan))
    val pitch = size.width / 47f
    repeat(47) { i ->
        val x = (i + 0.5f) * pitch
        val peak = 0.045f + 0.18f * abs(sin(i * 0.47f)) + 0.085f * cos(i * 1.83f)
        val half = size.height * peak.coerceAtLeast(0.025f)
        drawLine(paint, Offset(x, hub.y - half), Offset(x, hub.y + half),
            strokeWidth = pitch * 0.46f, alpha = 0.58f, cap = StrokeCap.Round)
    }
    val metal = Brush.sweepGradient(
        listOf(
            Color(0xFF7D89A0), Color(0xFF334458), Color(0xFFA0ECEF), Color.White,
            Color(0xFFF6E184), Color(0xFF6C7056), Color(0xFF28313B), Color(0xFFC9B4FD),
            Color(0xFFF2EEFE), Color(0xFF70FEF4), Color(0xFF3D6174), Color(0xFF7D89A0)
        ), hub
    )
    drawCircle(Color.Black.copy(alpha = 0.65f), radius * 1.10f, hub + Offset(0f, 1.dp.toPx()))
    drawCircle(metal, radius, hub)
    repeat(23) { i ->
        drawCircle(Color(0x45323642), radius * (0.33f + i * 0.028f), hub, style = Stroke(radius * 0.009f))
    }
    drawCircle(Color(0xB5F9FFFD), radius, hub, style = Stroke(radius * 0.022f))
    drawCircle(Color(0xFF14191F), radius * 0.32f, hub)
    drawCircle(metal, radius * 0.26f, hub)
    drawCircle(Color(0xFF080B11), radius * 0.145f, hub)
    drawCircle(Lime, radius * 0.32f, hub, style = Stroke(radius * 0.016f))
}

private fun DrawScope.drawPulse() {
    val r = size.minDimension * 0.342f
    if (r <= 0f) return
    drawRect(Brush.radialGradient(listOf(Color(0xFF551836), Color.Transparent), center, r * 1.9f))
    val spacing = 6.dp.toPx()
    for (x in 1..(size.width / spacing).toInt()) {
        for (y in 1..(size.height / spacing).toInt()) {
            drawCircle(Color(0x3EAA98C3), 0.52.dp.toPx(), Offset(x * spacing, y * spacing))
        }
    }
    val signal = Path().apply {
        val points = listOf(
            0f to 0f, 0.09f to 0f, 0.12f to -0.23f, 0.15f to 0.1f, 0.18f to -0.75f,
            0.21f to 0.64f, 0.24f to -0.14f, 0.27f to 0f, 0.71f to 0f, 0.75f to -0.18f,
            0.78f to 0.14f, 0.81f to -0.88f, 0.84f to 0.5f, 0.87f to -0.06f, 0.91f to 0f, 1f to 0f
        )
        moveTo(0f, center.y)
        for ((x, y) in points) lineTo(size.width * x, center.y + r * y)
    }
    val neon = Brush.horizontalGradient(listOf(Pink, Color(0xFFFF91C1), Violet, Cyan))
    drawPath(signal, neon, alpha = 0.21f, style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
    drawPath(signal, neon, style = Stroke(1.1.dp.toPx(), join = StrokeJoin.Round))

    val heart = Path().apply {
        moveTo(0f, -0.51f * r)
        cubicTo(-0.41f * r, -1.10f * r, -1.05f * r, -0.76f * r, -r, -0.17f * r)
        cubicTo(-0.95f * r, 0.27f * r, -0.41f * r, 0.6f * r, 0f, 0.97f * r)
        cubicTo(0.41f * r, 0.6f * r, 0.95f * r, 0.27f * r, r, -0.17f * r)
        cubicTo(1.05f * r, -0.76f * r, 0.41f * r, -1.10f * r, 0f, -0.51f * r)
        close()
        translate(center)
    }
    val gradient = Brush.linearGradient(
        listOf(Color.White, Pink, Color(0xFFE34CC9), Violet, Cyan),
        start = center - Offset(r, r), end = center + Offset(r, r)
    )
    drawPath(heart, Pink, alpha = 0.16f, style = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
    drawPath(heart, Color(0xFF28132E))
    drawPath(heart, gradient, alpha = 0.31f)
    drawPath(heart, gradient, style = Stroke(2.2.dp.toPx(), join = StrokeJoin.Round))
    drawPath(heart, Color.White, alpha = 0.6f, style = Stroke(0.56.dp.toPx(), join = StrokeJoin.Round))
}
