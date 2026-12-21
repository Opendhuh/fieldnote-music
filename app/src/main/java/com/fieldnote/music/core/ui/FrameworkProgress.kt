package com.fieldnote.music.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Draw the selected framework's time ruler in the same coordinates as the seek gesture. */
internal fun DrawScope.frameworkProgress(
    id: String,
    fraction: Float,
    played: Color,
    idle: Color,
    ink: Color,
    phase: Float,
    animated: Boolean
) {
    val head = fraction * size.width
    val y = center.y
    val h = size.height
    fun tint(x: Float) = if (x <= head) played else idle
    fun cursor(thickness: Float, color: Color = ink) {
        drawLine(color, Offset(head, 0f), Offset(head, h), thickness.dp.toPx())
    }
    when (id) {
        "brutal" -> {
            val edge = 2.dp.toPx()
            val thickness = h * .68f
            val start = Offset(0f, y - thickness / 2f)
            drawRect(played, start, Size(head, thickness))
            drawRect(ink, start, Size(size.width, thickness), style = Stroke(edge))
            drawLine(ink, Offset(head, start.y), Offset(head, start.y + thickness), edge)
        }
        "neu" -> {
            drawLine(idle, Offset(0f, y), Offset(size.width, y), 8.dp.toPx(), StrokeCap.Round)
            drawLine(played, Offset(0f, y), Offset(head, y), 6.dp.toPx(), StrokeCap.Round)
            drawCircle(ink, 10.dp.toPx(), Offset(head, y))
            drawCircle(played, 5.dp.toPx(), Offset(head, y))
        }
        "paper", "ice", "alloy" -> {
            val paper = id == "paper"
            val lineY = if (paper) y else h * .90f
            drawLine(idle, Offset(0f, lineY), Offset(size.width, lineY), 1.5.dp.toPx())
            drawLine(played, Offset(0f, lineY), Offset(head, lineY), 1.5.dp.toPx())
            val count = if (paper) 45 else 80
            for (i in 0..count) {
                val x = size.width * i / count
                val length = when {
                    paper -> if (i % 5 == 0) .25f else .12f
                    i % 10 == 0 -> -.82f
                    i % 5 == 0 -> -.50f
                    else -> -.26f
                }
                drawLine(tint(x), Offset(x, lineY), Offset(x, lineY + length * h), 1.35.dp.toPx())
            }
            cursor(if (id == "alloy") 4f else 2f, played)
        }
        "night", "maximal" -> {
            val ornate = id == "maximal"
            for (i in 0..64) {
                val x = i * size.width / 64f
                val cy = if (ornate) y else y + sin(i * .34f) * h * .17f
                val r = if (i % 5 == 0) 3f else if (i % 2 == 0) 1.85f else .95f
                val center = Offset(x, cy)
                drawCircle(tint(x), r.dp.toPx(), center)
                if (i % 8 == 3) {
                    val len = 5.dp.toPx()
                    val sparkle = Offset(x, h * .21f)
                    rotate(if (animated) phase * 90f else 0f, sparkle) {
                        drawLine(tint(x), sparkle - Offset(len, 0f), sparkle + Offset(len, 0f), 1.dp.toPx())
                        drawLine(tint(x), sparkle - Offset(0f, len), sparkle + Offset(0f, len), 1.dp.toPx())
                    }
                }
            }
            val marker = Offset(head, if (ornate) y else y + sin(fraction * 64f * .34f) * h * .17f)
            drawCircle(played, 6.dp.toPx(), marker)
            drawCircle(played, 10.dp.toPx(), marker, style = Stroke(1.dp.toPx()))
        }
        "scope" -> {
            repeat(18) { i ->
                val x = size.width * i / 18
                drawLine(idle.copy(alpha = .22f), Offset(x, 0f), Offset(x, h), 1f)
            }
            var last = Offset(0f, y)
            for (i in 1..312) {
                val x = size.width * i / 312
                val signal = sin(i * .19f) * sin(i * .056f) * .32f + sin(i * .39f) * .11f
                val next = Offset(x, y + h * signal)
                drawLine(tint(x), last, next, 1.65.dp.toPx(), StrokeCap.Round)
                last = next
            }
            cursor(1.6f)
        }
        else -> {
            val count = when (id) {
                "construct" -> 52
                "dark" -> 50
                "future" -> 100
                else -> 81
            }
            val slot = size.width / count
            for (i in 0 until count) {
                val x = slot * (i + .5f)
                val wave = .5f + .5f * sin(i * .97f + .5f) * sin(i * .36f + .7f)
                val live = if (animated && abs(x - head) < 4f * slot)
                    .08f * sin(phase * PI * 2 + i).toFloat() else 0f
                val amplitude = (.11f + wave * (.31f + .50f * abs(sin(i * .27f))) + live).coerceIn(.08f, .99f)
                val dy = amplitude * y
                val color = tint(x)
                when (id) {
                    "dark" -> {
                        val steps = (amplitude * 10).toInt().coerceAtLeast(1)
                        repeat(steps) { j ->
                            drawRect(color, Offset(x - slot * .32f, h - (j + 1) * h / 10), Size(slot * .64f, h * .075f))
                        }
                    }
                    "construct" -> drawLine(color, Offset(x - dy * .3f, y + dy), Offset(x + dy * .3f, y - dy), slot * .62f)
                    else -> drawLine(color, Offset(x, y - dy), Offset(x, y + dy), slot * .62f,
                        if (id == "future") StrokeCap.Round else StrokeCap.Butt)
                }
            }
            cursor(2f)
        }
    }
}
