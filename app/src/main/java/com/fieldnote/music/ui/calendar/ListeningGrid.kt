package com.fieldnote.music.ui.calendar

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val shortDate = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT)
private val hourLabels = List(24) { it.toString().padStart(2, '0') + ":00" }

/** One threshold table drives both the plot and its key. */
internal enum class OpticalHeat(val ink: Color, val radius: Float, val legend: String) {
    EMPTY(Color(0xFF2B3747), 1f, ""),
    SINGLE(Color(0xFF396785), 1.95f, "1 次"),
    LIGHT(Color(0xFF2D98DA), 2.65f, "2–3"),
    REPEAT(Color(0xFF65D7FF), 3.18f, "4–8"),
    HOT(Color(0xFFFF793E), 3.55f, "9+");

    companion object {
        fun forPlays(n: Int) = when (n) {
            0 -> EMPTY
            1 -> SINGLE
            2, 3 -> LIGHT
            in 4..8 -> REPEAT
            else -> HOT
        }
    }
}

/** Draw fixed data points; only the selection ring settles after a change. */
@Composable
internal fun ListeningGrid(
    dates: List<LocalDate>,
    days: List<ListeningDay>,
    diaryDates: Set<String>,
    first: Int,
    columns: Int,
    selected: Int,
    hour: Int,
    onPick: (Int, Int) -> Unit
) {
    val optical = FieldnoteColors.IsVoid
    val ink = FieldnoteColors.TextPrimary
    val muted = FieldnoteColors.TextSecondary
    val accent = FieldnoteColors.AccentInk
    val accentFill = if (FieldnoteColors.FrameworkId == "brutal") Color(0xFFDFFF37) else FieldnoteColors.AccentLime
    val base = FieldnoteColors.OriginalCanvasBase
    val brutal = FieldnoteColors.FrameworkId == "brutal"
    val motionMs = FieldnoteColors.MotionMs
    val selectedColumn = selected - first
    val currentColumn by rememberUpdatedState(selectedColumn)
    val pick by rememberUpdatedState(onPick)
    val scale = remember { Animatable(1f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(selected, hour, motionMs, dragging) {
        if (motionMs > 0 && !dragging && hour != ALL_HOURS) {
            scale.snapTo(1.5f)
            scale.animateTo(1f, tween(motionMs))
        } else scale.snapTo(1f)
    }
    val labels = remember(dates) { dates.map { it.format(shortDate) } }
    val hint = "横轴日期，纵轴当地时间。选中 ${dates[selected]}，" +
        if (hour < 0) "全天" else "${hourLabels[hour]} 起一小时，${days[selected].at(hour).size} 次播放"
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(248.dp).semantics { contentDescription = hint }
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val fontPx = with(LocalDensity.current) { 11.sp.toPx() }.coerceAtMost(minOf(width / 29, height / 19))
        val paint = remember(fontPx) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.MONOSPACE
                textSize = fontPx
            }
        }
        val grid = remember(width, height, columns, paint) {
            CalendarGrid(width, height, columns, paint.measureText("00/00"), fontPx)
        }
        val ticks = remember(grid, selectedColumn) { grid.dateTicks(selectedColumn) }
        Canvas(
            Modifier.fillMaxSize().pointerInput(grid, first) {
                // Keep one pointer handler alive for the full gesture, even as selection changes.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val initial = grid.pick(down.position.x, down.position.y, currentColumn)
                    pick(first + initial.index, initial.hour)
                    var last = initial
                    try {
                        while (true) {
                            val input = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!input.pressed) break
                            input.consume()
                            val next = grid.pick(input.position.x, input.position.y, currentColumn)
                            if (last != next) {
                                dragging = true
                                pick(first + next.index, next.hour)
                                last = next
                            }
                        }
                    } finally {
                        dragging = false
                    }
                }
            }
        ) {
            val sx = grid.x(selectedColumn)
            val right = grid.left + columns * grid.stepX
            val native = drawContext.canvas.nativeCanvas
            val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
            fun label(value: String, x: Float, y: Float, active: Boolean) {
                paint.color = (if (active) accent else muted).toArgb()
                paint.isFakeBoldText = active
                native.drawText(value, x, y - (paint.descent() + paint.ascent()) / 2, paint)
            }
            if (optical) {
                val w = minOf(grid.stepX, 10.dp.toPx())
                drawRect(
                    Brush.verticalGradient(listOf(Color(0x593AAFFF), Color(0x0D3AAFFF))),
                    Offset(sx - w / 2, 0f), Size(w, grid.bottom)
                )
                drawLine(accent, Offset(sx - w / 2, 0f), Offset(sx + w / 2, 0f), 1.4f.dp.toPx())
            } else {
                drawRect(
                    accentFill.copy(alpha = if (brutal) .42f else .14f),
                    Offset(sx - grid.stepX / 2, 0f), Size(grid.stepX, grid.bottom)
                )
                drawLine(accent.copy(alpha = .85f), Offset(sx, 0f), Offset(sx, grid.bottom), 1.dp.toPx())
            }
            paint.textAlign = Paint.Align.RIGHT
            for (row in 0..23) {
                val active = row == hour
                if (!active && !(row % 4 == 0 || row == 23)) continue
                if (!active && hour >= 0 && abs(row - hour) < 2) continue
                val sy = grid.y(row)
                if (!optical || active) drawLine(
                    if (optical) Color(0x619DDAFF) else if (active) accent else ink.copy(alpha = .18f),
                    Offset(grid.left, sy), Offset(right, sy), 1.dp.toPx(),
                    pathEffect = if (active && !optical) null else dash
                )
                label(hourLabels[row], grid.left - 5.dp.toPx(), sy, active)
            }
            paint.textAlign = Paint.Align.CENTER
            val unit = minOf(grid.stepX, grid.stepY) * .46f
            for (column in 0 until columns) {
                val day = first + column
                val x = grid.x(column)
                for (row in 0..23) {
                    val n = days[day].at(row).size
                    if (optical) {
                        val level = OpticalHeat.forPlays(n)
                        drawCircle(level.ink, unit * level.radius / 4.2f, Offset(x, grid.y(row)))
                        continue
                    }
                    val color = when (n) {
                        0 -> ink.copy(alpha = .16f)
                        1 -> ink.copy(alpha = .55f)
                        2, 3 -> ink
                        else -> if (brutal) accentFill else accent
                    }
                    val r = when (n) {
                        0 -> unit * .33f
                        1 -> unit * .57f
                        2, 3 -> unit * .78f
                        else -> unit
                    }
                    val center = Offset(x, grid.y(row))
                    drawCircle(color, r, center)
                    if (brutal && n > 3) drawCircle(ink, r, center, style = Stroke(.8.dp.toPx()))
                }
                if (dates[day].toString() in diaryDates) {
                    val mid = grid.bottom + .54f * fontPx
                    val r = minOf(fontPx * .29f, grid.stepX * .38f)
                    val diamond = Path().apply {
                        moveTo(x, mid-r); lineTo(x+r, mid); lineTo(x, mid+r); lineTo(x-r, mid); close()
                    }
                    drawPath(diamond, if (selected == day) accent else ink)
                }
                if (column in ticks) label(labels[day], x, grid.bottom + 1.73f * fontPx, selected == day)
            }
            if (hour >= 0) {
                val at = Offset(sx, grid.y(hour))
                if (optical) {
                    drawCircle(ink, unit * 1.2f * scale.value, at, style = Stroke(1.dp.toPx()))
                } else {
                    drawCircle(base, unit * 1.55f, at)
                    drawCircle(accent, unit * 1.55f * scale.value, at, style = Stroke(1.6.dp.toPx()))
                    if (days[selected].at(hour).isNotEmpty()) drawCircle(ink, unit * .8f, at)
                }
            }
        }
    }
}
