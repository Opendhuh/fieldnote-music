package com.fieldnote.music.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Draw in the card's original illustration space so compact and tablet layouts
// share the same stroke weights and none of the circular motifs get squeezed.
internal fun DrawScope.drawUrPrint(
    id: String, daily: Boolean, ink: Color, detail: Color, paper: Color
) {
    val factor = minOf(size.width / 140f, size.height / 74f)
    if (factor <= 0f) return
    translate(center.x - 70f * factor, center.y - 37f * factor) {
        scale(factor, factor, Offset.Zero) {
            val hub = Offset(70f, 37f)
            when {
                id == "construct" && daily -> {
                    drawCircle(ink, 33f, Offset(57f, 36f))
                    drawPath(Path().apply {
                        moveTo(26f, 47f); lineTo(130f, 6f); lineTo(130f, 66f); close()
                    }, paper)
                    for (x in listOf(106f, 117f)) drawLine(ink, Offset(x, 4f), Offset(x - 21f, 68f), 6f)
                }
                id == "brutal" && daily -> {
                    repeat(17) { rotate(it * 360f / 17, hub) { drawLine(ink, hub, Offset(70f, 3f), 6f) } }
                    drawCircle(ink, 15f, hub)
                }
                id == "construct" || id == "brutal" -> {
                    drawPath(Path().apply {
                        moveTo(10f, 38f); lineTo(50f, 15f); lineTo(50f, 30f)
                        lineTo(96f, 4f); lineTo(96f, 27f); lineTo(130f, 10f)
                        lineTo(90f, 51f); lineTo(90f, 37f); lineTo(45f, 67f)
                        lineTo(45f, 43f); lineTo(10f, 61f); close()
                    }, ink)
                    drawLine(ink, Offset(20f, 19f), Offset(43f, 6f), 4f)
                    drawLine(ink, Offset(103f, 60f), Offset(125f, 39f), 4f)
                }
                id == "scope" || id == "alloy" -> {
                    repeat(38) { i ->
                        val a = 1 + abs(sin(i * .27f) * cos(i * .14f)) * 24f
                        val x = 10f + i * 3.25f
                        drawLine(ink, Offset(x, 37f - a), Offset(x, 37f + a), 2f, alpha = if (daily) 1f else .32f)
                    }
                    if (daily) {
                        for (x in listOf(7f, 133f)) drawLine(ink, Offset(x, 5f), Offset(x, 69f), 1.5f)
                        repeat(25) { i ->
                            drawCircle(ink, .9f, Offset(10f + i * 5, 9f))
                            drawCircle(ink, .9f, Offset(10f + i * 5, 65f))
                        }
                    } else drawPath(Path().apply {
                        moveTo(5f, 37f); lineTo(36f, 37f); lineTo(46f, 22f); lineTo(53f, 53f)
                        lineTo(74f, 4f); lineTo(88f, 61f); lineTo(95f, 37f); lineTo(134f, 37f)
                    }, ink, style = Stroke(3f))
                }
                id == "future" -> repeat(21) { i ->
                    val y = (i / 20f - .5f) * 48f
                    val t = if (daily) 0f else 25f
                    drawPath(Path().apply {
                        moveTo(8f, 37f + y)
                        cubicTo(36f, 10f + t - y, 42f, 58f - y, 67f, 35f + y)
                        cubicTo(92f, 12f + y * 3, 110f, 32f + y - t, 132f, 39f - y)
                    }, ink, alpha = .4f + i * .03f, style = Stroke(1.15f))
                }
                id == "night" -> {
                    repeat(8) { i ->
                        val rx = 21 + i * 4.5f
                        val ry = 15 + i * .5f
                        rotate(if (daily) -24f else -21f + i * 3, hub) {
                            drawOval(ink, hub - Offset(rx, ry), Size(2 * rx, 2 * ry), style = Stroke(.95f))
                        }
                    }
                    drawCircle(ink, 12f, hub)
                    drawStar(ink, 107f, 16f, 8f)
                    drawStar(ink, 29f, 51f, 5f)
                }
                id == "maximal" && daily -> {
                    repeat(23) { i ->
                        rotate(i * 360f / 23, hub) {
                            drawOval(ink, Offset(62f, 2f), Size(16f, 34f), style = Stroke(1.4f))
                        }
                    }
                    drawCircle(ink, 10f, hub)
                    drawStar(ink, 18f, 37f, 12f)
                    drawStar(ink, 122f, 37f, 12f)
                }
                !daily -> {
                    val heart = Path().apply {
                        moveTo(70f, 67f)
                        cubicTo(-6f, -6f, 58f, 2f, 70f, 20f)
                        cubicTo(82f, 2f, 146f, -6f, 70f, 67f)
                        close()
                    }
                    if (id == "maximal") {
                        repeat(7) { i -> scale(1f - i * .12f, hub) {
                            drawPath(heart, ink, style = Stroke(2f))
                        } }
                        drawStar(ink, 12f, 38f, 10f)
                        drawStar(ink, 128f, 38f, 10f)
                    } else repeat(24) { i ->
                        rotate((i - 12) * .92f, hub) {
                            scale(1f - i * .026f, 1f, hub) {
                                drawPath(heart, ink, style = Stroke(1f))
                            }
                        }
                    }
                }
                id == "paper" || id == "ice" -> {
                    repeat(21) { i ->
                        drawPath(Path().apply {
                            moveTo(14f, 60 - i * .8f)
                            cubicTo(26f, 30 + i * 1.8f, 42f, 9 + i * 1.75f, 65f, 29f - i)
                            cubicTo(88f, 49 - i * 3.75f, 102f, 51f, 128f, 3 + i * 2.2f)
                        }, ink, style = Stroke(.9f))
                    }
                    drawCircle(ink, 10f, Offset(41f, 17f))
                }
                else -> {
                    repeat(35) { i ->
                        val rx = 4 + i * 1.02f
                        val ry = 7 + i * .8f
                        drawOval(ink, Offset(70 - rx, 39 - i * .18f - ry), Size(2 * rx, 2 * ry), style = Stroke(.8f))
                    }
                    drawCircle(detail, 10f, Offset(70f, 31f))
                }
            }
        }
    }
}

private fun DrawScope.drawStar(ink: Color, x: Float, y: Float, r: Float) {
    drawPath(Path().apply {
        moveTo(x, y - r)
        lineTo(x + r * .25f, y - r * .25f); lineTo(x + r, y)
        lineTo(x + r * .25f, y + r * .25f); lineTo(x, y + r)
        lineTo(x - r * .25f, y + r * .25f); lineTo(x - r, y)
        lineTo(x - r * .25f, y - r * .25f); close()
    }, ink)
}

internal fun DrawScope.drawDeckPrint(id: String, ink: Color, accent: Color, detail: Color) {
    val w = size.width
    val h = size.height
    when (id) {
        "scope" -> {
            val step = 14.dp.toPx()
            val grid = accent.copy(alpha = .10f)
            repeat((w / step).toInt()) { drawLine(grid, Offset(it * step, 0f), Offset(it * step, h)) }
            repeat((h / step).toInt()) { drawLine(grid, Offset(0f, it * step), Offset(w, it * step)) }
        }
        "alloy" -> repeat(36) { i ->
            val x = w * (.08f + i * .01f)
            val a = h * (.01f + abs(cos(i * .33f) * sin(i * .14f)) * .11f)
            drawLine(detail, Offset(x, h * .55f - a), Offset(x, h * .55f + a), w * .005f, alpha = .18f)
        }
        "paper" -> {
            val step = 25.dp.toPx()
            repeat((h / step).toInt()) { i ->
                val y = (i + 1) * step
                drawLine(ink, Offset(0f, y), Offset(w, y), .6.dp.toPx(), alpha = .1f)
            }
        }
        "ice" -> repeat(20) { i ->
            drawPath(Path().apply {
                val t = i * .035f
                moveTo(0f, h * (.2f + t))
                cubicTo(w * .25f, h * (1.2f - t), w * .42f, h * (.32f - t), w * .6f, h * .48f)
                cubicTo(w * .78f, h * (.64f + t), w * .8f, h * .3f, w, h * (.45f + t))
            }, detail, alpha = .5f, style = Stroke(.5.dp.toPx()))
        }
        "future", "night" -> {
            val hub = Offset(w * .68f, h * .50f)
            rotate(-25f, hub) {
                repeat(5) { i ->
                    val rx = w * (.21f + i * .04f)
                    val ry = h * (.35f - i * .04f)
                    drawOval(detail, hub - Offset(rx, ry), Size(2 * rx, 2 * ry), alpha = .68f - i * .12f,
                        style = Stroke(.7.dp.toPx()))
                }
            }
            repeat(48) { i ->
                drawCircle(ink, (if (i % 9 == 0) 1.3.dp else .52.dp).toPx(),
                    Offset((i * .618f % 1f) * w, (.5f + cos(i * 7.55f) * .45f) * h), alpha = .45f)
            }
        }
        "construct" -> {
            drawPath(Path().apply {
                moveTo(.54f * w, h); lineTo(.83f * w, 0f); lineTo(w, 0f); lineTo(w, h); close()
            }, ink)
            drawPath(Path().apply {
                moveTo(w, 0f); lineTo(w, h); lineTo(.54f * w, .79f * h)
                lineTo(.60f * w, .61f * h); lineTo(.47f * w, 0f); close()
            }, detail)
        }
        "maximal" -> repeat(2) { side ->
            translate(if (side == 0) 0f else w, 0f) {
                scale((if (side == 0) w else -w) / 358f, h / 184f, Offset.Zero) {
                    drawPath(Path().apply {
                        moveTo(9f, 170f); cubicTo(71f, 145f, 23f, 117f, 18f, 94f)
                        cubicTo(9f, 58f, 62f, 54f, 47f, 88f); cubicTo(2f, 118f, -3f, 10f, 97f, 37f)
                    }, accent, style = Stroke(1.8f))
                    for (hub in listOf(Offset(37f, 131f), Offset(51f, 38f))) {
                        repeat(8) { i ->
                            rotate(i * 45f, hub) {
                                drawOval(detail, hub - Offset(5.8f, 22f), Size(11.6f, 21f))
                            }
                        }
                        drawCircle(accent, 6.5f, hub)
                    }
                    drawStar(accent, 60f, 87f, 9f)
                    drawStar(accent, 20f, 26f, 6f)
                    drawStar(accent, 59f, 157f, 7f)
                }
            }
        }
    }
}
