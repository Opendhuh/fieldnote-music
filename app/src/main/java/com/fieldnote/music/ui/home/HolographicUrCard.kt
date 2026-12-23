package com.fieldnote.music.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.readableOn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CardDate = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT)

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
    val dateCode = remember(date) { date.format(CardDate) }
    if (opticalLibrary) {
        OpticalRecommendations(dateCode, dailyCount, dailyLoading, pulseCount, pulseLoading, onDaily, onPulse)
        return
    }
    // One shared sensor. With reduced motion there is no listener or fallback animation.
    val tilt = if (Colors.ReduceMotion) null else rememberTiltState()
    val gap = if (homeSoft) 17.dp else 11.dp
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        HolographicUrCard(true, dateCode, dailyCount, dailyLoading, tilt, onDaily, Modifier.weight(1f))
        HolographicUrCard(false, dateCode, pulseCount, pulseLoading, tilt, onPulse, Modifier.weight(1f))
    }
}

@Composable
private fun HolographicUrCard(
    daily: Boolean,
    date: String,
    count: Int?,
    loading: Boolean,
    tilt: State<Offset>?,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val id = homeId
    val soft = homeSoft
    val theatre = id == "maximal"
    val detail = homeDetail
    val fill = when {
        theatre -> if (daily) Color(0xFFEB9BC2) else Color(0xFFFDD46A)
        id == "graphite" && daily -> Color(0xFFEEEADD)
        id == "paper" -> if (daily) Color(0xFFF9F4E7) else Color(0xFF7C4331)
        id == "construct" -> if (daily) detail else Color(0xFF191917)
        id == "brutal" -> if (daily) detail else Colors.AccentLime
        id == "alloy" && !daily -> detail
        (id == "future" || id == "night") && !daily -> Color(0xFF282959)
        soft || daily -> Colors.SurfaceRaised
        else -> Colors.AccentLime
    }
    val ink = readableOn(
        when {
            theatre -> Color(0xFF311037)
            id == "graphite" || id == "alloy" || id == "brutal" -> Color(0xFF141515)
            id == "paper" -> if (daily) Color(0xFF78442D) else Color(0xFFFFF5DE)
            id == "construct" -> if (daily) Color(0xFF151515) else Color(0xFFFFF8E5)
            (id == "future" || id == "night") && !daily -> Color(0xFFE1E4FF)
            soft || daily -> Colors.TextPrimary
            else -> Colors.OnAccent
        }, fill
    )
    val print = when {
        soft || (id == "future" && daily) -> Colors.AccentInk
        id == "construct" && !daily -> detail
        else -> ink
    }
    val title = if (daily) "网易云日推" else "心动模式"
    val state = when {
        loading -> if (daily) "同步中…" else "生成中…"
        count != null -> "$count 首"
        daily -> "待同步"
        else -> "自动生成"
    }
    val pulse = if (loading && tilt != null) {
        rememberInfiniteTransition(label = "UR sync").animateFloat(
            .24f, 1f, infiniteRepeatable(tween(400), RepeatMode.Reverse), label = "Sync LED"
        )
    } else null
    val outline = when {
        id == "brutal" -> Modifier.border(2.5.dp, Colors.TextPrimary, homeShape)
        theatre -> Modifier.border(1.dp, ink, homeShape)
        (soft && tilt == null) || (daily && !homePoster && !soft) ->
            Modifier.border(1.dp, Colors.BorderHairline, homeShape)
        else -> Modifier
    }
    val fontScale = LocalDensity.current.fontScale
    Column(
        modifier.fillMaxHeight()
            .semantics { stateDescription = if (daily) "$date，$state" else state }
            .homeAction(enabled = !loading, onClick = onClick)
            .homeLift().clip(homeShape).background(fill).then(outline)
            .drawWithContent {
                drawContent()
                // Read tilt only in the drawing phase. The print itself has its own display list.
                val light = tilt?.value ?: return@drawWithContent
                val origin = center + Offset(size.width * light.x + size.height * .3f * light.y, 0f)
                val diagonal = Offset(size.width * .32f, size.width * .14f)
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        .32f to detail.copy(.035f),
                        .49f to Color.White.copy(.16f),
                        .56f to Color(0x1000F0FF),
                        1f to Color.Transparent,
                        start = origin - diagonal, end = origin + diagonal
                    )
                )
            }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        horizontalAlignment = if (theatre) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Box(Modifier.height(64.dp).fillMaxWidth()) {
            Canvas(Modifier.matchParentSize().graphicsLayer()) {
                drawUrPrint(id, daily, print, detail, Color(0xFFF3ECD8))
                if (id == "paper" || theatre) {
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                    val x = size.width - 8.dp.toPx()
                    drawLine(ink, Offset(x, size.height * .36f), Offset(x, size.height),
                        strokeWidth = .8.dp.toPx(), alpha = .4f, pathEffect = dashes)
                }
            }
            if (daily) {
                Text(date, modifier = Modifier.align(Alignment.TopStart).background(fill.copy(.92f)),
                    color = ink, fontFamily = MonoFont, fontWeight = FontWeight.Bold,
                    fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1)
            }
            if (!loading) {
                Icon(Icons.Rounded.NorthEast, null, Modifier.align(Alignment.TopEnd).size(16.dp), tint = ink)
            } else {
                Box(Modifier.align(Alignment.TopEnd).size(8.dp).graphicsLayer {
                    alpha = pulse?.value ?: 1f
                }.background(ink, CircleShape))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            title, color = ink, fontFamily = homeFont, fontWeight = FontWeight.ExtraBold,
            fontSize = if (fontScale > 1.3f) 16.sp else 18.sp,
            lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            (if (daily) "UR // DAILY" else "UR // PULSE") + "  ·  " + state,
            color = ink, fontFamily = MonoFont, fontWeight = FontWeight.Medium, fontSize = 10.sp,
            lineHeight = 15.sp, letterSpacing = 0.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}
