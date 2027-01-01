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
                    // Rococo oval cartouche mirror with scalloped rocaille shell crest & symmetrical C/S-scrolls
                    // Beaded oval frame
                    drawOval(ink, Offset(47f, 17f), Size(46f, 40f), style = Stroke(1.6f))
                    drawOval(ink.copy(alpha = .65f), Offset(51f, 21f), Size(38f, 32f), style = Stroke(.95f))
                    repeat(16) { i ->
                        val a = Math.toRadians(i * 22.5)
                        drawCircle(ink, 1.15f, Offset(70f + cos(a).toFloat() * 25.5f, 37f + sin(a).toFloat() * 22.5f))
                    }
                    // Rocaille shell crown at top & small finial at bottom
                    repeat(7) { i ->
                        val a = Math.toRadians(-148.0 + i * 19.3)
                        val len = if (i == 3) 13f else 10.5f - abs(i - 3) * 1.1f
                        drawLine(ink, Offset(70f, 16f), Offset(70f + cos(a).toFloat() * len, 16f + sin(a).toFloat() * len), 1.35f)
                        drawCircle(ink, 1.1f, Offset(70f + cos(a).toFloat() * len, 16f + sin(a).toFloat() * len))
                    }
                    drawCircle(ink, 4.2f, hub, style = Stroke(1.3f))
                    drawStar(ink, 70f, 37f, 8.5f)
                    // Sweeping Baroque S-scroll wings flanking the cartouche
                    for (dir in listOf(-1f, 1f)) {
                        drawPath(Path().apply {
                            moveTo(70f + dir * 24f, 25f)
                            cubicTo(70f + dir * 40f, 8f, 70f + dir * 56f, 16f, 70f + dir * 46f, 28f)
                            cubicTo(70f + dir * 39f, 35f, 70f + dir * 33f, 28f, 70f + dir * 38f, 23f)
                        }, ink, style = Stroke(1.6f))
                        drawPath(Path().apply {
                            moveTo(70f + dir * 24f, 49f)
                            cubicTo(70f + dir * 40f, 66f, 70f + dir * 56f, 58f, 70f + dir * 46f, 46f)
                            cubicTo(70f + dir * 39f, 39f, 70f + dir * 33f, 46f, 70f + dir * 38f, 51f)
                        }, ink, style = Stroke(1.6f))
                        drawPath(Path().apply {
                            moveTo(70f + dir * 46f, 28f)
                            cubicTo(70f + dir * 64f, 28f, 70f + dir * 64f, 46f, 70f + dir * 46f, 46f)
                        }, ink.copy(alpha = .75f), style = Stroke(1.2f))
                        drawCircle(ink, 1.8f, Offset(70f + dir * 58f, 37f))
                        drawCircle(ink, 1.3f, Offset(70f + dir * 38f, 23f))
                        drawCircle(ink, 1.3f, Offset(70f + dir * 38f, 51f))
                    }
                }
                !daily -> {
                    val heart = Path().apply {
                        moveTo(70f, 67f)
                        cubicTo(-6f, -6f, 58f, 2f, 70f, 20f)
                        cubicTo(82f, 2f, 146f, -6f, 70f, 67f)
                        close()
                    }
                    if (id == "maximal") {
                        // Crowned Baroque filigree heart with swirling Rococo volutes & draped pearl swags
                        translate(0f, 3f) {
                            scale(.86f, .86f, hub) {
                                drawPath(heart, ink, style = Stroke(2.2f))
                                scale(.78f, .78f, hub) {
                                    drawPath(heart, ink.copy(alpha = .8f), style = Stroke(1.3f))
                                }
                            }
                        }
                        // Small Rococo scalloped crown perched above the heart cleft
                        repeat(5) { i ->
                            val a = Math.toRadians(-140.0 + i * 25.0)
                            val len = if (i == 2) 11f else 8.5f
                            drawLine(ink, Offset(70f, 16f), Offset(70f + cos(a).toFloat() * len, 16f + sin(a).toFloat() * len), 1.35f)
                            drawCircle(ink, 1.15f, Offset(70f + cos(a).toFloat() * len, 16f + sin(a).toFloat() * len))
                        }
                        drawStar(ink, 70f, 39f, 6.5f)
                        // Symmetrical Baroque C-scroll flourishes & pearl drops
                        for (dir in listOf(-1f, 1f)) {
                            drawPath(Path().apply {
                                moveTo(70f + dir * 27f, 22f)
                                cubicTo(70f + dir * 48f, 4f, 70f + dir * 62f, 24f, 70f + dir * 47f, 36f)
                                cubicTo(70f + dir * 37f, 43f, 70f + dir * 34f, 31f, 70f + dir * 42f, 29f)
                            }, ink, style = Stroke(1.55f))
                            drawPath(Path().apply {
                                moveTo(70f + dir * 18f, 56f)
                                cubicTo(70f + dir * 38f, 68f, 70f + dir * 58f, 56f, 70f + dir * 50f, 44f)
                            }, ink.copy(alpha = .85f), style = Stroke(1.3f))
                            // Hanging pearl bead garland
                            for (k in 0..3) {
                                val t = k / 3f
                                val px = 70f + dir * (34f + t * 22f)
                                val py = 46f + sin(t * 3.14159f) * 8f
                                drawCircle(ink, 1.25f, Offset(px, py))
                            }
                            drawCircle(ink, 1.7f, Offset(70f + dir * 56f, 20f))
                        }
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
        "maximal" -> {
            // Baroque & Rococo Opera Box: draped crimson velvet swags, gilded acanthus S-scrolls,
            // rocaille shells, Versailles celadon/rose cameos, and pearl filigree beading
            val burgundy = Color(0xFF6B1438)
            val rose = Color(0xFFD97896)
            val celadon = Color(0xFF5FA8A0)
            val pearl = Color(0xFFFFF4D6)
            // Soft chiaroscuro damask arches in background
            val stepX = w / 7f
            for (c in 0..7) {
                val cx = c * stepX
                drawOval(
                    burgundy.copy(alpha = .28f),
                    Offset(cx - stepX * .55f, h * .08f),
                    Size(stepX * 1.1f, h * .84f),
                    style = Stroke(1.2.dp.toPx())
                )
            }
            repeat(2) { side ->
                translate(if (side == 0) 0f else w, 0f) {
                    scale((if (side == 0) w else -w) / 358f, h / 184f, Offset.Zero) {
                        // Top Baroque velvet opera swag drapery with gilded trim & hanging tassel
                        val swag = Path().apply {
                            moveTo(0f, 0f); lineTo(106f, 0f)
                            cubicTo(86f, 36f, 44f, 48f, 14f, 56f)
                            lineTo(0f, 68f); close()
                        }
                        drawPath(swag, burgundy.copy(alpha = .75f))
                        drawPath(Path().apply {
                            moveTo(106f, 0f); cubicTo(86f, 36f, 44f, 48f, 14f, 56f)
                        }, accent.copy(alpha = .9f), style = Stroke(2.2f))
                        drawPath(Path().apply {
                            moveTo(96f, 0f); cubicTo(78f, 28f, 42f, 39f, 12f, 46f)
                        }, rose.copy(alpha = .65f), style = Stroke(1.1f))
                        // Golden tassel drop
                        drawLine(accent, Offset(18f, 55f), Offset(18f, 75f), 1.6f)
                        drawCircle(pearl, 2.6f, Offset(18f, 57f))
                        drawPath(Path().apply {
                            moveTo(18f, 72f); lineTo(13f, 84f); lineTo(23f, 84f); close()
                        }, accent.copy(alpha = .85f))

                        // Sweeping gilded Baroque acanthus S-scrolls & C-volutes
                        drawPath(Path().apply {
                            moveTo(8f, 174f)
                            cubicTo(48f, 172f, 88f, 146f, 78f, 114f)
                            cubicTo(71f, 92f, 42f, 94f, 44f, 112f)
                            cubicTo(46f, 124f, 60f, 122f, 58f, 113f)
                        }, accent.copy(alpha = .9f), style = Stroke(2.1f))
                        drawPath(Path().apply {
                            moveTo(14f, 166f)
                            cubicTo(44f, 164f, 78f, 143f, 70f, 116f)
                        }, pearl.copy(alpha = .55f), style = Stroke(1f))
                        // Secondary counter-scroll curving into upper cameo
                        drawPath(Path().apply {
                            moveTo(68f, 102f)
                            cubicTo(94f, 86f, 98f, 52f, 72f, 48f)
                            cubicTo(56f, 46f, 52f, 62f, 64f, 65f)
                        }, accent.copy(alpha = .82f), style = Stroke(1.7f))

                        // Rocaille shell ornament tucked in lower corner
                        val shellBase = Offset(22f, 162f)
                        repeat(7) { i ->
                            val a = Math.toRadians(-115.0 + i * 16.5)
                            val len = 24f - abs(i - 3) * 2.6f
                            val tip = Offset(shellBase.x + cos(a).toFloat() * len, shellBase.y + sin(a).toFloat() * len)
                            drawLine(accent.copy(alpha = .78f), shellBase, tip, 1.4f)
                            drawCircle(pearl.copy(alpha = .85f), 1.6f, tip)
                        }

                        // Versailles celadon & rose oval cameo medallion
                        val cameo = Offset(44f, 106f)
                        drawOval(celadon.copy(alpha = .55f), cameo - Offset(13f, 16f), Size(26f, 32f))
                        drawOval(accent, cameo - Offset(13f, 16f), Size(26f, 32f), style = Stroke(1.6f))
                        drawOval(pearl.copy(alpha = .75f), cameo - Offset(9f, 12f), Size(18f, 24f), style = Stroke(.9f))
                        drawCircle(rose.copy(alpha = .9f), 4f, cameo)

                        // Delicate Rococo pearl bead garland
                        for (k in 0..7) {
                            val t = k / 7f
                            val px = 14f + t * 76f
                            val py = 146f - sin(t * 3.14159f) * 14f
                            drawCircle(pearl.copy(alpha = .78f), 1.5f, Offset(px, py))
                        }
                        drawStar(pearl, 76f, 32f, 5.5f)
                        drawStar(accent, 90f, 152f, 6f)
                    }
                }
            }
        }
    }
}

/**
 * Framework-specific 46x46 vector jacket emblems for music collection rows.
 * Excludes Void Shards (uses minimal optical glyphs) and HEX (independent 3D UI).
 */
internal fun DrawScope.drawCollectionPrint(
    id: String,
    seed: Long,
    isLocal: Boolean,
    ink: Color,
    accent: Color,
    detail: Color,
    surface: Color
) {
    val side = minOf(size.width, size.height)
    val factor = side / 46f
    if (factor <= 0f) return
    val variant = ((seed and 0x7fff_ffffL) % 3L).toInt()
    translate(center.x - 23f * factor, center.y - 23f * factor) {
        scale(factor, factor, Offset.Zero) {
            val hub = Offset(23f, 23f)
            when (id) {
                // 石墨工业：四角套准标 + 工业声波柱 / 磁带存储卡匣
                "graphite" -> {
                    val mark = detail.copy(alpha = .75f)
                    // Corner registration ticks
                    for (sx in listOf(4f, 42f)) {
                        val dx = if (sx < 23f) 4.5f else -4.5f
                        for (sy in listOf(4f, 42f)) {
                            val dy = if (sy < 23f) 4.5f else -4.5f
                            drawLine(mark, Offset(sx, sy), Offset(sx + dx, sy), 1.1f)
                            drawLine(mark, Offset(sx, sy), Offset(sx, sy + dy), 1.1f)
                        }
                    }
                    if (isLocal) {
                        // Industrial storage cartridge
                        drawRect(ink.copy(alpha = .16f), Offset(9f, 11f), Size(28f, 24f))
                        drawRect(ink, Offset(9f, 11f), Size(28f, 24f), style = Stroke(1.4f))
                        drawRect(accent, Offset(13f, 15f), Size(13f, 3.2f))
                        drawCircle(accent, 1.8f, Offset(32f, 16.6f))
                        for (i in 0..4) {
                            val x = 13.5f + i * 4.8f
                            drawLine(ink.copy(alpha = .75f), Offset(x, 28f), Offset(x, 34f), 1.5f)
                        }
                    } else {
                        // Industrial spectrum bars with top rail
                        drawLine(detail.copy(alpha = .6f), Offset(8f, 10.5f), Offset(38f, 10.5f), 1f)
                        drawCircle(accent, 1.7f, Offset(10f + variant * 13f, 10.5f))
                        val heights = when (variant) {
                            0 -> floatArrayOf(7f, 14f, 20f, 11f, 18f, 9f, 13f)
                            1 -> floatArrayOf(12f, 8f, 16f, 21f, 13f, 17f, 8f)
                            else -> floatArrayOf(9f, 17f, 12f, 19f, 10f, 21f, 14f)
                        }
                        heights.forEachIndexed { i, h ->
                            val x = 10.5f + i * 4.15f
                            val hot = (i == 2 + variant % 2) || (i == 4 + variant % 2)
                            drawLine(
                                if (hot) accent else ink.copy(alpha = .82f),
                                Offset(x, 37f),
                                Offset(x, 37f - h),
                                2.3f
                            )
                        }
                    }
                }

                // 冷灰仪表：明色新拟物压槽圆表盘 + 精密指示指针 / 双槽音频模块
                "neu" -> {
                    if (isLocal) {
                        // Soft recessed dual-bay media slot
                        drawRoundRect(
                            detail.copy(alpha = .24f), Offset(7f, 10f), Size(32f, 26f),
                            androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                        )
                        drawRoundRect(
                            ink.copy(alpha = .55f), Offset(7f, 10f), Size(32f, 26f),
                            androidx.compose.ui.geometry.CornerRadius(8f, 8f), style = Stroke(1.3f)
                        )
                        drawLine(ink.copy(alpha = .45f), Offset(13f, 20f), Offset(33f, 20f), 2.4f)
                        drawLine(accent, Offset(13f, 20f), Offset(24f, 20f), 2.4f)
                        drawCircle(accent, 2.6f, Offset(16f, 28.5f))
                        drawCircle(detail.copy(alpha = .75f), 2.6f, Offset(23f, 28.5f))
                        drawCircle(detail.copy(alpha = .75f), 2.6f, Offset(30f, 28.5f))
                    } else {
                        // Soft tactile precision dial
                        drawCircle(detail.copy(alpha = .22f), 16.5f, hub)
                        drawCircle(ink.copy(alpha = .22f), 16.5f, hub, style = Stroke(1.1f))
                        repeat(12) { i ->
                            val a = Math.toRadians(i * 30.0)
                            val r1 = if (i % 3 == 0) 11.8f else 13.4f
                            drawLine(
                                if (i % 3 == 0) accent.copy(alpha = .85f) else ink.copy(alpha = .42f),
                                Offset(23f + cos(a).toFloat() * r1, 23f + sin(a).toFloat() * r1),
                                Offset(23f + cos(a).toFloat() * 15.2f, 23f + sin(a).toFloat() * 15.2f),
                                if (i % 3 == 0) 1.5f else 1f
                            )
                        }
                        drawCircle(surface, 8.2f, hub)
                        drawCircle(ink.copy(alpha = .35f), 8.2f, hub, style = Stroke(1.2f))
                        val pointerDeg = -50f + variant * 52f
                        rotate(pointerDeg, hub) {
                            drawLine(accent, hub, Offset(23f, 11.5f), 2.1f)
                        }
                        drawCircle(accent, 2.3f, hub)
                    }
                }

                // 暗夜控制台：精致留白黑胶唱盘 + 偏置金属唱臂 / 双轨控制台模块
                "dark" -> {
                    if (isLocal) {
                        // Night deck hardware storage twin faders
                        drawRoundRect(
                            detail.copy(alpha = .25f), Offset(8f, 9f), Size(30f, 28f),
                            androidx.compose.ui.geometry.CornerRadius(6f, 6f), style = Stroke(1.2f)
                        )
                        for (i in 0..2) {
                            val y = 15.5f + i * 7.5f
                            drawLine(detail.copy(alpha = .5f), Offset(13f, y), Offset(33f, y), 2f)
                            val knobX = listOf(26f, 19f, 29f)[i]
                            drawLine(accent.copy(alpha = .85f), Offset(13f, y), Offset(knobX, y), 2f)
                            drawCircle(ink, 2.4f, Offset(knobX, y))
                        }
                    } else {
                        // Clean dark vinyl platter with sparse grooves + angled tonearm
                        val disc = Offset(20.5f, 24.5f)
                        drawCircle(ink.copy(alpha = .14f), 14.5f, disc)
                        drawCircle(ink.copy(alpha = .68f), 14.5f, disc, style = Stroke(1.3f))
                        drawCircle(detail.copy(alpha = .55f), 10.8f, disc, style = Stroke(.9f))
                        drawCircle(detail.copy(alpha = .45f), 7.6f, disc, style = Stroke(.8f))
                        drawCircle(accent, 4.3f, disc)
                        drawCircle(surface, 1.4f, disc)
                        // Offset tonearm
                        val pivot = Offset(37.5f, 10.5f)
                        drawCircle(ink.copy(alpha = .85f), 2.2f, pivot)
                        val tipY = 26f + variant * 3.5f
                        drawLine(ink.copy(alpha = .9f), pivot, Offset(33.5f, tipY), 1.6f)
                        drawLine(accent, Offset(33.5f, tipY), Offset(29.8f, tipY + 2.8f), 2f)
                        // Tiny status LED
                        drawCircle(accent, 1.4f, Offset(9f, 10f))
                    }
                }

                // 暖纸手账：纸胶带贴角相纸 + 山脊手账波浪 / 折角档案夹
                "paper" -> {
                    // Ruled notebook margin lines
                    for (y in listOf(14f, 22f, 30f, 38f)) {
                        drawLine(detail.copy(alpha = .45f), Offset(5f, y), Offset(41f, y), .75f)
                    }
                    if (isLocal) {
                        // Folded paper archive card + clip
                        val card = Path().apply {
                            moveTo(10f, 9f); lineTo(29f, 9f); lineTo(36f, 16f)
                            lineTo(36f, 37f); lineTo(10f, 37f); close()
                        }
                        drawPath(card, surface)
                        drawPath(card, ink.copy(alpha = .75f), style = Stroke(1.3f))
                        drawPath(Path().apply {
                            moveTo(29f, 9f); lineTo(29f, 16f); lineTo(36f, 16f)
                        }, ink.copy(alpha = .65f), style = Stroke(1.2f))
                        drawLine(accent, Offset(15f, 23f), Offset(31f, 23f), 1.6f)
                        drawLine(ink.copy(alpha = .55f), Offset(15f, 28.5f), Offset(26f, 28.5f), 1.3f)
                    } else {
                        // Polaroid frame with diagonal masking tape + wavy journal contour + stamp
                        drawRect(surface, Offset(8f, 10f), Size(30f, 28f))
                        drawRect(ink.copy(alpha = .62f), Offset(8f, 10f), Size(30f, 28f), style = Stroke(1.1f))
                        // Top masking tape strip
                        rotate(if (variant == 1) 7f else -8f, Offset(23f, 9f)) {
                            drawRect(accent.copy(alpha = .32f), Offset(15f, 6.2f), Size(16f, 5.2f))
                        }
                        // Organic ridge curves inside polaroid
                        repeat(4) { i ->
                            val baseY = 23f + i * 3.1f
                            val shift = variant * 2.2f
                            drawPath(Path().apply {
                                moveTo(10.5f, baseY)
                                cubicTo(
                                    17f, baseY - 5.5f + shift * .4f,
                                    27f, baseY + 4.5f - shift * .4f,
                                    35.5f, baseY - 2f
                                )
                            }, if (i == 0) accent else ink.copy(alpha = .55f), style = Stroke(1.05f))
                        }
                        // Editorial circular stamp
                        val stamp = Offset(if (variant == 2) 30f else 16f, 16.5f)
                        drawCircle(accent.copy(alpha = .85f), 3.1f, stamp, style = Stroke(1.2f))
                        drawCircle(accent, 1.1f, stamp)
                    }
                }

                // 工业灰橙：精密金属面板 + 螺丝铆钉 + 游标卡尺刻度
                "alloy" -> {
                    // Four corner machined rivets
                    for (rx in listOf(6.5f, 39.5f)) {
                        for (ry in listOf(6.5f, 39.5f)) {
                            drawCircle(detail.copy(alpha = .85f), 1.3f, Offset(rx, ry))
                        }
                    }
                    if (isLocal) {
                        // Machined chamfered drive bay
                        val plate = Path().apply {
                            moveTo(10f, 11f); lineTo(31f, 11f); lineTo(36f, 16f)
                            lineTo(36f, 35f); lineTo(10f, 35f); close()
                        }
                        drawPath(plate, detail.copy(alpha = .24f))
                        drawPath(plate, ink.copy(alpha = .8f), style = Stroke(1.3f))
                        drawRect(accent, Offset(14f, 16f), Size(5f, 14f))
                        drawLine(ink.copy(alpha = .7f), Offset(23f, 19f), Offset(31f, 19f), 1.5f)
                        drawLine(ink.copy(alpha = .7f), Offset(23f, 24f), Offset(31f, 24f), 1.5f)
                        drawLine(ink.copy(alpha = .45f), Offset(23f, 29f), Offset(29f, 29f), 1.5f)
                    } else {
                        // Precision vernier caliper scale + sliding orange cursor
                        drawLine(ink.copy(alpha = .82f), Offset(7f, 24f), Offset(39f, 24f), 1.4f)
                        repeat(9) { i ->
                            val x = 9f + i * 3.5f
                            val tall = i % 4 == 0
                            val h = if (tall) 7.5f else if (i % 2 == 0) 5f else 3.2f
                            drawLine(ink.copy(alpha = if (tall) .9f else .55f), Offset(x, 24f - h), Offset(x, 24f), 1.2f)
                            drawLine(detail.copy(alpha = .65f), Offset(x, 24f), Offset(x, 24f + h * .7f), 1f)
                        }
                        val cursorX = 16f + variant * 7f
                        drawPath(Path().apply {
                            moveTo(cursorX, 14.5f); lineTo(cursorX - 3.6f, 9.5f); lineTo(cursorX + 3.6f, 9.5f); close()
                        }, accent)
                        drawLine(accent, Offset(cursorX, 14.5f), Offset(cursorX, 36f), 1.7f)
                    }
                }

                // 冰川实验室：清透透明光盘 + 冰青高光折弧 / 六边形晶体样本
                "ice" -> {
                    if (isLocal) {
                        // Hexagonal glacial crystal specimen
                        val hex = Path().apply {
                            repeat(6) { i ->
                                val a = Math.toRadians(i * 60.0 - 30.0)
                                val px = 23f + cos(a).toFloat() * 14.5f
                                val py = 23f + sin(a).toFloat() * 14.5f
                                if (i == 0) moveTo(px, py) else lineTo(px, py)
                            }
                            close()
                        }
                        drawPath(hex, accent.copy(alpha = .12f))
                        drawPath(hex, accent.copy(alpha = .85f), style = Stroke(1.3f))
                        drawLine(detail.copy(alpha = .7f), Offset(23f, 8.5f), Offset(23f, 37.5f), .9f)
                        drawLine(detail.copy(alpha = .7f), Offset(10.5f, 15.8f), Offset(35.5f, 30.2f), .9f)
                        drawLine(detail.copy(alpha = .7f), Offset(35.5f, 15.8f), Offset(10.5f, 30.2f), .9f)
                        drawCircle(accent, 2.5f, hub)
                    } else {
                        // Frosted transparent CD with light refraction arcs + glacial contour
                        drawCircle(accent.copy(alpha = .10f), 15.5f, hub)
                        drawCircle(detail.copy(alpha = .85f), 15.5f, hub, style = Stroke(1.2f))
                        drawCircle(accent.copy(alpha = .75f), 5.2f, hub, style = Stroke(1.2f))
                        drawCircle(surface, 2.4f, hub)
                        // Optical shimmer arcs
                        val startA = -42f + variant * 36f
                        drawArc(
                            accent, startA, 54f, false,
                            Offset(11.5f, 11.5f), Size(23f, 23f), style = Stroke(2.1f)
                        )
                        drawArc(
                            ink.copy(alpha = .45f), startA + 180f, 48f, false,
                            Offset(11.5f, 11.5f), Size(23f, 23f), style = Stroke(1.5f)
                        )
                        // Minimal laboratory crosshair ticks
                        drawLine(detail.copy(alpha = .7f), Offset(4f, 23f), Offset(7.5f, 23f), 1f)
                        drawLine(detail.copy(alpha = .7f), Offset(38.5f, 23f), Offset(42f, 23f), 1f)
                    }
                }

                // 深空天文台：倾角椭圆星轨 + 四芒星 / 星仪罗盘
                "night" -> {
                    // Subtle starfield dust
                    drawCircle(ink.copy(alpha = .55f), 1f, Offset(8f, 9f))
                    drawCircle(ink.copy(alpha = .45f), .8f, Offset(38f, 37f))
                    drawCircle(accent.copy(alpha = .65f), 1f, Offset(37f, 10f))
                    if (isLocal) {
                        // Observatory astrolabe compass
                        drawCircle(detail.copy(alpha = .75f), 15f, hub, style = Stroke(1f))
                        rotate(32f, hub) {
                            drawOval(accent.copy(alpha = .75f), Offset(10f, 15.5f), Size(26f, 15f), style = Stroke(1.1f))
                        }
                        drawLine(detail.copy(alpha = .6f), Offset(23f, 5f), Offset(23f, 41f), .8f)
                        drawLine(detail.copy(alpha = .6f), Offset(5f, 23f), Offset(41f, 23f), .8f)
                        drawStar(accent, 23f, 23f, 5.5f)
                    } else {
                        // Tilted elliptical star orbits + four-point stars
                        val tilt = -28f + variant * 26f
                        rotate(tilt, hub) {
                            drawOval(detail.copy(alpha = .7f), Offset(6f, 15f), Size(34f, 16f), style = Stroke(1.05f))
                            drawOval(accent.copy(alpha = .85f), Offset(10f, 17.5f), Size(26f, 11f), style = Stroke(1.15f))
                        }
                        drawCircle(accent, 3.6f, hub)
                        drawStar(ink, 35f - variant * 3f, 11.5f, 4.4f)
                        drawStar(accent, 11.5f + variant * 2f, 34.5f, 3.2f)
                    }
                }

                // 复古示波器：CRT 荧光网格 + 双卷轴磁带 / 示波器波形
                "scope" -> {
                    val grid = accent.copy(alpha = .16f)
                    for (g in listOf(11.5f, 23f, 34.5f)) {
                        drawLine(grid, Offset(g, 4f), Offset(g, 42f), .8f)
                        drawLine(grid, Offset(4f, g), Offset(42f, g), .8f)
                    }
                    if (isLocal) {
                        // Retro twin-reel cassette deck
                        drawRoundRect(
                            accent.copy(alpha = .82f), Offset(6.5f, 11f), Size(33f, 24f),
                            androidx.compose.ui.geometry.CornerRadius(3f, 3f), style = Stroke(1.35f)
                        )
                        for (cx in listOf(15.5f, 30.5f)) {
                            drawCircle(accent, 4.2f, Offset(cx, 21.5f), style = Stroke(1.3f))
                            drawCircle(ink, 1.5f, Offset(cx, 21.5f))
                        }
                        drawLine(detail.copy(alpha = .85f), Offset(15.5f, 17.3f), Offset(30.5f, 17.3f), 1f)
                        drawPath(Path().apply {
                            moveTo(14f, 35f); lineTo(16.5f, 29.5f); lineTo(29.5f, 29.5f); lineTo(32f, 35f)
                        }, accent.copy(alpha = .75f), style = Stroke(1.2f))
                    } else {
                        // Phosphor green oscilloscope pulse wave
                        val wave = Path().apply {
                            when (variant) {
                                0 -> {
                                    moveTo(5f, 23f); lineTo(12f, 23f); lineTo(15.5f, 15f)
                                    lineTo(19f, 31f); lineTo(24f, 8.5f); lineTo(28.5f, 35.5f)
                                    lineTo(32f, 23f); lineTo(41f, 23f)
                                }
                                1 -> {
                                    moveTo(5f, 23f)
                                    cubicTo(11f, 7f, 17f, 7f, 23f, 23f)
                                    cubicTo(29f, 39f, 35f, 39f, 41f, 23f)
                                }
                                else -> {
                                    moveTo(5f, 28f); lineTo(11f, 28f); lineTo(11f, 14f)
                                    lineTo(20f, 14f); lineTo(20f, 32f); lineTo(29f, 32f)
                                    lineTo(29f, 12f); lineTo(36f, 12f); lineTo(36f, 23f); lineTo(41f, 23f)
                                }
                            }
                        }
                        drawPath(wave, accent.copy(alpha = .28f), style = Stroke(4.2f))
                        drawPath(wave, accent, style = Stroke(1.8f))
                    }
                }

                // 红楔：构成主义海报几何拼贴（红楔、实心圆与粗黑斜线）
                "construct" -> {
                    if (isLocal) {
                        // Interlocking geometric square + red diagonal wedge
                        drawRect(ink, Offset(7f, 7f), Size(20f, 20f))
                        drawPath(Path().apply {
                            moveTo(15f, 39f); lineTo(39f, 11f); lineTo(39f, 39f); close()
                        }, accent)
                        drawCircle(surface, 4.5f, Offset(17f, 17f))
                        drawLine(ink, Offset(8f, 36f), Offset(22f, 22f), 2.8f)
                    } else when (variant) {
                        0 -> {
                            drawCircle(ink, 13.5f, Offset(18.5f, 23f))
                            drawPath(Path().apply {
                                moveTo(14f, 29f); lineTo(41f, 9f); lineTo(41f, 37f); close()
                            }, accent)
                            drawCircle(surface, 3.6f, Offset(16.5f, 19.5f))
                        }
                        1 -> {
                            drawPath(Path().apply {
                                moveTo(5f, 39f); lineTo(25f, 7f); lineTo(35f, 39f); close()
                            }, accent)
                            drawLine(ink, Offset(8f, 12f), Offset(39f, 26f), 4.2f)
                            drawCircle(ink, 5.2f, Offset(34f, 14f))
                        }
                        else -> {
                            drawRect(accent, Offset(6f, 8f), Size(14f, 30f))
                            drawCircle(ink, 11.5f, Offset(29f, 24f))
                            drawPath(Path().apply {
                                moveTo(16f, 38f); lineTo(41f, 20f); lineTo(41f, 38f); close()
                            }, surface)
                            drawLine(ink, Offset(12f, 14f), Offset(39f, 14f), 2.6f)
                        }
                    }
                }

                // 巴洛克 & 洛可可珍珠白瓷宫廷徽章：鎏金串珠环 + 扇贝浮雕 / 椭圆浮雕镜 / 凡尔赛卷草纹章
                "maximal" -> {
                    val gold = Color(0xFFC69332)
                    val deepGold = Color(0xFF9C6D1E)
                    val burgundy = Color(0xFF831E41)
                    val celadon = Color(0xFF438C86)
                    val rose = Color(0xFFC85E7B)
                    val pearl = Color(0xFFFFFCF5)
                    drawCircle(gold, 20.2f, hub, style = Stroke(1.35f))
                    // 16 gilded filigree beads framing the porcelain medallion
                    repeat(16) { i ->
                        val a = Math.toRadians(i * 22.5)
                        drawCircle(
                            if (i % 2 == 0) gold else rose.copy(alpha = .82f),
                            .95f,
                            Offset(23f + cos(a).toFloat() * 17.4f, 23f + sin(a).toFloat() * 17.4f)
                        )
                    }
                    if (isLocal) {
                        // Baroque arched mirror + rocaille shell top + burgundy cameo
                        val arch = Path().apply {
                            moveTo(14f, 34f); lineTo(14f, 22f)
                            cubicTo(14f, 15.5f, 18.5f, 13f, 23f, 12f)
                            cubicTo(27.5f, 13f, 32f, 15.5f, 32f, 22f)
                            lineTo(32f, 34f); close()
                        }
                        drawPath(arch, celadon.copy(alpha = .24f))
                        drawPath(arch, deepGold, style = Stroke(1.35f))
                        drawOval(burgundy, Offset(18f, 18f), Size(10f, 12f))
                        drawOval(gold, Offset(18f, 18f), Size(10f, 12f), style = Stroke(.95f))
                        drawCircle(pearl, 1.5f, Offset(23f, 24f))
                        repeat(5) { i ->
                            val a = Math.toRadians(-140.0 + i * 25.0)
                            drawLine(deepGold, Offset(23f, 12f), Offset(23f + cos(a).toFloat() * 4.5f, 12f + sin(a).toFloat() * 4.5f), 1.15f)
                        }
                    } else when (variant) {
                        0 -> {
                            // Rococo scalloped rocaille shell crest + twin C-scrolls
                            val base = Offset(23f, 31.5f)
                            repeat(9) { i ->
                                val a = Math.toRadians(-152.0 + i * 15.5)
                                val r = 14.2f - abs(i - 4) * 1.1f
                                val tip = Offset(base.x + cos(a).toFloat() * r, base.y + sin(a).toFloat() * r)
                                drawLine(if (i % 2 == 0) deepGold else rose, base, tip, 1.35f)
                                drawCircle(gold, 1.05f, tip)
                            }
                            for (dir in listOf(-1f, 1f)) {
                                drawPath(Path().apply {
                                    moveTo(23f + dir * 2f, 32f)
                                    cubicTo(23f + dir * 10f, 36f, 23f + dir * 13f, 28f, 23f + dir * 8.5f, 27.5f)
                                }, deepGold, style = Stroke(1.25f))
                            }
                            drawCircle(burgundy, 3f, base)
                            drawCircle(gold, 3f, base, style = Stroke(1f))
                        }
                        1 -> {
                            // Baroque oval cameo cartouche + symmetrical C-scroll ears
                            drawOval(burgundy, Offset(15.5f, 13.5f), Size(15f, 19f))
                            drawOval(gold, Offset(15.5f, 13.5f), Size(15f, 19f), style = Stroke(1.4f))
                            drawOval(pearl.copy(alpha = .85f), Offset(18f, 16f), Size(10f, 14f), style = Stroke(.85f))
                            for (dir in listOf(-1f, 1f)) {
                                drawPath(Path().apply {
                                    moveTo(23f + dir * 7.5f, 16.5f)
                                    cubicTo(23f + dir * 14f, 15f, 23f + dir * 14f, 31f, 23f + dir * 7.5f, 29.5f)
                                }, deepGold, style = Stroke(1.3f))
                            }
                            drawCircle(burgundy, 1.4f, Offset(23f, 10.5f))
                            drawCircle(gold, 1.15f, Offset(19.5f, 11.5f))
                            drawCircle(gold, 1.15f, Offset(26.5f, 11.5f))
                            drawStar(pearl, 23f, 23f, 3.8f)
                        }
                        else -> {
                            // Versailles twin S-scroll filigree crest + celadon cabochon
                            for (dir in listOf(-1f, 1f)) {
                                drawPath(Path().apply {
                                    moveTo(23f, 11f)
                                    cubicTo(23f + dir * 13f, 10f, 23f + dir * 14f, 23f, 23f + dir * 6f, 24.5f)
                                    cubicTo(23f + dir * 14f, 26f, 23f + dir * 12f, 36f, 23f, 35f)
                                }, deepGold, style = Stroke(1.35f))
                                drawCircle(rose, 1.35f, Offset(23f + dir * 10.5f, 16.5f))
                                drawCircle(rose, 1.35f, Offset(23f + dir * 10.5f, 29.5f))
                            }
                            drawOval(celadon, Offset(18.5f, 18f), Size(9f, 10f))
                            drawOval(gold, Offset(18.5f, 18f), Size(9f, 10f), style = Stroke(1.1f))
                            drawCircle(pearl, 1.7f, hub)
                        }
                    }
                }

                // 光轨：未来主义青光流线 + 悬浮环轨与轨道节点
                "future" -> {
                    if (isLocal) {
                        // Concentric orbital rings with laser slash
                        drawCircle(detail.copy(alpha = .6f), 16f, hub, style = Stroke(1.1f))
                        drawCircle(accent.copy(alpha = .88f), 10.5f, hub, style = Stroke(1.5f))
                        drawLine(accent, Offset(8f, 35f), Offset(38f, 11f), 1.4f)
                        drawCircle(ink, 2.8f, hub)
                        drawCircle(accent, 2.2f, Offset(34.5f, 14f))
                    } else {
                        // Flowing ribbon curves + orbiting node
                        repeat(4) { i ->
                            val shift = (i - 1.5f) * 4.4f
                            val waveAmp = if (variant == 1) -11f else 11f
                            drawPath(Path().apply {
                                moveTo(5f, 23f + shift)
                                cubicTo(
                                    16f, 23f + shift - waveAmp,
                                    30f, 23f + shift + waveAmp,
                                    41f, 23f + shift * .6f
                                )
                            }, if (i == 1 || i == 2) accent else detail.copy(alpha = .7f), style = Stroke(1.3f))
                        }
                        val orb = Offset(14f + variant * 9f, 14f + variant * 6f)
                        drawCircle(accent.copy(alpha = .32f), 5.5f, orb)
                        drawCircle(ink, 2.3f, orb)
                    }
                }

                // 粗印：粗野主义高反差版画（放射芒 / 闪电折带 / 粗块网格）
                "brutal" -> {
                    if (isLocal) {
                        // Raw brutalist diagonal stripes + solid center block
                        repeat(6) { i ->
                            val x = -6f + i * 10f
                            drawLine(ink, Offset(x, 42f), Offset(x + 26f, 4f), 3.6f)
                        }
                        drawRect(surface, Offset(12f, 12f), Size(22f, 22f))
                        drawRect(ink, Offset(12f, 12f), Size(22f, 22f), style = Stroke(2.8f))
                        drawRect(ink, Offset(18.5f, 18.5f), Size(9f, 9f))
                    } else when (variant) {
                        0 -> {
                            // High-contrast sunburst rays
                            repeat(12) { i ->
                                rotate(i * 30f, hub) {
                                    drawLine(ink, hub, Offset(23f, 4f), 2.8f)
                                }
                            }
                            drawCircle(surface, 7.5f, hub)
                            drawCircle(ink, 4.5f, hub)
                        }
                        1 -> {
                            // Raw jagged bolt slash
                            drawPath(Path().apply {
                                moveTo(7f, 26f); lineTo(20f, 10f); lineTo(20f, 20f)
                                lineTo(39f, 7f); lineTo(26f, 36f); lineTo(26f, 25f)
                                lineTo(7f, 39f); close()
                            }, ink)
                        }
                        else -> {
                            // Offset brutalist checkerboard blocks
                            drawRect(ink, Offset(5f, 5f), Size(18f, 18f))
                            drawRect(ink, Offset(23f, 23f), Size(18f, 18f))
                            drawCircle(surface, 4.5f, Offset(14f, 14f))
                            drawRect(ink, Offset(27f, 9f), Size(10f, 10f), style = Stroke(2.6f))
                            drawLine(ink, Offset(7f, 35f), Offset(19f, 27f), 3.2f)
                        }
                    }
                }

                // 兜底：简洁双轨标识
                else -> {
                    drawCircle(ink.copy(alpha = .75f), 14f, hub, style = Stroke(1.4f))
                    drawCircle(accent, 4.5f, hub)
                }
            }
        }
    }
}
