package com.fieldnote.music.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors as C
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.theme.neumorphicRaised
import kotlin.math.roundToInt

/** Thumb position is in tabs, so resizing or rotating never needs a pixel offset restored. */
@Composable
internal fun FrameworkDock(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val focus by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val feedback = LocalHapticFeedback.current
    val id = C.FrameworkId
    val optical = C.IsVoid
    val shape = RoundedCornerShape(C.Framework.radius.coerceAtMost(18).dp)
    val tabShape = RoundedCornerShape((C.Framework.radius - 3).coerceIn(0, 14).dp)
    val neu = id == "neu" || id == "dark"
    val solid = id in setOf("construct", "brutal", "graphite", "alloy", "maximal")
    val size = labels.size
    var drag by remember { mutableStateOf<Float?>(null) }
    val destination = drag ?: selected.toFloat()
    val animated by animateFloatAsState(
        destination, tween(if (drag != null) 0 else C.MotionMs), label = "activeTab"
    )
    val position = drag ?: animated
    val preview = destination.roundToInt()
    fun choose(index: Int) {
        if (index == focus) return
        if (C.HapticEnabled) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        select(index)
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().heightIn(min = 58.dp)
            .then(if (optical) Modifier.drawBehind {
                drawLine(C.BorderHairline, Offset.Zero, Offset(this.size.width, 0f), 1f)
            } else if (neu) Modifier.neumorphicPressed(18.dp) else Modifier.background(C.SurfaceRaised, shape)
                .border(if (id == "brutal") 2.dp else 1.dp, C.BorderHairline, shape))
            .padding(4.dp)
            .pointerInput(size) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = focus.toFloat() },
                    onDragEnd = {
                        val target = drag?.roundToInt()
                        drag = null
                        if (target != null) choose(target)
                    },
                    onDragCancel = { drag = null }
                ) { change, amount ->
                    change.consume()
                    val stride = this.size.width / size.toFloat()
                    if (stride > 0f) drag = ((drag ?: focus.toFloat()) + amount / stride).coerceIn(0f, size - 1f)
                }
            }
    ) {
        val step = maxWidth / size
        Box(Modifier.matchParentSize()) {
            val thumb = when {
                optical -> Modifier.drawBehind {
                    drawLine(Brush.horizontalGradient(listOf(Color(0xFF1EA8FF), Color(0xFFFF5A14))),
                        Offset(this.size.width * .19f, 0f), Offset(this.size.width * .81f, 0f), 1.dp.toPx())
                }
                neu -> Modifier.neumorphicRaised(14.dp, 3.dp, 5.dp)
                solid -> Modifier.background(C.AccentLime, tabShape)
                else -> Modifier.clip(tabShape).background(C.AccentLime.copy(alpha = .12f)).drawBehind {
                    val ink = C.AccentInk
                    val edge = 2.dp.toPx()
                    val y = this.size.height - edge
                    val fringe = 8.dp.toPx()
                    val band = Size(this.size.width, edge)
                    if (!C.ReduceMotion && id in setOf("future", "scope", "night")) {
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, ink.copy(alpha = .44f)),
                            y - fringe, y), Offset(0f, y - fringe), Size(this.size.width, fringe))
                    }
                    drawRect(ink, Offset(0f, y), band)
                }
            }
            Box(Modifier.offset { IntOffset((step.toPx() * position).roundToInt(), 0) }
                .width(step).fillMaxHeight().then(thumb))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            labels.forEachIndexed { index, title ->
                val active = index == preview
                val color = when {
                    !active -> C.TextSecondary
                    optical -> C.TextPrimary
                    solid -> C.OnAccent
                    else -> C.AccentInk
                }
                Column(
                    Modifier.weight(1f).heightIn(min = 50.dp).clip(tabShape)
                        .selectable(index == selected, role = Role.Tab) { choose(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(title, color = color, fontSize = 13.sp, maxLines = 1,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    Text(listOf("LIB", "CAL", "SRC", "SET")[index], fontSize = 10.sp,
                        fontFamily = MonoFont, color = if (optical && active) C.AccentInk else color, maxLines = 1)
                }
            }
        }
    }
}
