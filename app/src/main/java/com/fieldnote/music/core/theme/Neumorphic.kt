package com.fieldnote.music.core.theme

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun frameworkRadius(requested: Dp): Dp =
    if (FieldnoteColors.FrameworkId in setOf("neu", "dark")) requested
    else minOf(requested, FieldnoteColors.Framework.radius.dp)

private fun Modifier.printSurface(radius: Dp, background: Color, pressed: Boolean): Modifier {
    if (FieldnoteColors.IsVoid) return this
    val style = FieldnoteColors.FrameworkId
    val ink = FieldnoteColors.BorderHairline
    val accent = FieldnoteColors.AccentInk
    val fillet = frameworkRadius(radius)
    return drawBehind {
        val r = CornerRadius(fillet.toPx())
        val stroke = if (style == "brutal") 2.dp.toPx() else 1.dp.toPx()
        if (style == "brutal" && !pressed && !FieldnoteColors.ReduceMotion) {
            drawRect(ink, topLeft = Offset(stroke, stroke), size = size)
        }
        drawRoundRect(background, cornerRadius = r)
        drawRoundRect(if (pressed) accent else ink, cornerRadius = r, style = Stroke(stroke))
        if (style == "maximal" && size.minDimension > 32.dp.toPx() && !FieldnoteColors.ReduceMotion) {
            val inset = 3.5.dp.toPx()
            val w = size.width
            val h = size.height
            drawRoundRect(accent.copy(alpha = .58f), Offset(inset, inset),
                androidx.compose.ui.geometry.Size(w - 2 * inset, h - 2 * inset),
                CornerRadius((r.x - inset).coerceAtLeast(0f)), Stroke(.75.dp.toPx()))
            if (size.minDimension > 54.dp.toPx()) {
                // Rococo scalloped corner flourishes + pearl beading
                val arcR = 6.5.dp.toPx()
                val pearl = 1.4.dp.toPx()
                val corners = listOf(
                    Triple(Offset(inset, inset), 0f, Offset(inset + arcR * .72f, inset + arcR * .72f)),
                    Triple(Offset(w - inset, inset), 90f, Offset(w - inset - arcR * .72f, inset + arcR * .72f)),
                    Triple(Offset(w - inset, h - inset), 180f, Offset(w - inset - arcR * .72f, h - inset - arcR * .72f)),
                    Triple(Offset(inset, h - inset), 270f, Offset(inset + arcR * .72f, h - inset - arcR * .72f))
                )
                for ((origin, startA, dot) in corners) {
                    drawArc(
                        accent.copy(alpha = .72f), startA, 90f, false,
                        origin - Offset(arcR, arcR),
                        androidx.compose.ui.geometry.Size(2 * arcR, 2 * arcR),
                        style = Stroke(.95.dp.toPx())
                    )
                    drawCircle(Color(0xFFC85A78).copy(alpha = .85f), pearl, dot)
                }
            }
        }
    }
}

fun Modifier.neumorphicRaised(
    cornerRadius: Dp = 20.dp,
    elevation: Dp = 6.dp,
    blurRadius: Dp = 12.dp,
    backgroundColor: Color = FieldnoteColors.SurfaceRaised,
    lightShadowColor: Color = FieldnoteColors.NeuHighlight,
    darkShadowColor: Color = FieldnoteColors.ShadowDark
): Modifier = if (FieldnoteColors.FrameworkId !in setOf("neu", "dark") || FieldnoteColors.ReduceMotion) {
    printSurface(cornerRadius, backgroundColor, pressed = false)
} else this.drawBehind {
    val radiusPx = cornerRadius.toPx()
    val offsetPx = elevation.toPx()
    val blurPx = blurRadius.toPx()

    drawIntoCanvas { canvas ->
        val darkPaint = Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                color = darkShadowColor.toArgb()
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }
        val lightPaint = Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                color = lightShadowColor.toArgb()
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
        }

        canvas.drawRoundRect(
            left = offsetPx, top = offsetPx,
            right = size.width + offsetPx, bottom = size.height + offsetPx,
            radiusX = radiusPx, radiusY = radiusPx,
            paint = darkPaint
        )
        canvas.drawRoundRect(
            left = -offsetPx, top = -offsetPx,
            right = size.width - offsetPx, bottom = size.height - offsetPx,
            radiusX = radiusPx, radiusY = radiusPx,
            paint = lightPaint
        )
    }

    drawRoundRect(
        color = backgroundColor,
        cornerRadius = CornerRadius(radiusPx, radiusPx)
    )
}

fun Modifier.neumorphicPressed(
    cornerRadius: Dp = 14.dp,
    depth: Dp = 3.dp,
    blurRadius: Dp = 6.dp,
    backgroundColor: Color = FieldnoteColors.SurfaceRecessed
): Modifier = if (FieldnoteColors.FrameworkId !in setOf("neu", "dark") || FieldnoteColors.ReduceMotion) {
    printSurface(cornerRadius, backgroundColor, pressed = true)
} else this.drawWithContent {
    val radiusPx = cornerRadius.toPx()
    val depthPx = depth.toPx()
    val blurPx = blurRadius.toPx()

    drawRoundRect(
        color = backgroundColor,
        cornerRadius = CornerRadius(radiusPx, radiusPx)
    )

    val clipShape = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )
        )
    }

    drawContent()

    clipPath(clipShape) {
        drawIntoCanvas { canvas ->
            val innerDark = Paint().apply {
                asFrameworkPaint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = depthPx * 2.2f
                    color = FieldnoteColors.ShadowDark.copy(alpha = 0.85f).toArgb()
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
            val innerLight = Paint().apply {
                asFrameworkPaint().apply {
                    isAntiAlias = true
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = depthPx * 2f
                    color = FieldnoteColors.NeuHighlight.copy(alpha = 0.85f).toArgb()
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
            canvas.drawRoundRect(
                left = depthPx, top = depthPx,
                right = size.width + depthPx, bottom = size.height + depthPx,
                radiusX = radiusPx, radiusY = radiusPx,
                paint = innerDark
            )
            canvas.drawRoundRect(
                left = -depthPx, top = -depthPx,
                right = size.width - depthPx, bottom = size.height - depthPx,
                radiusX = radiusPx, radiusY = radiusPx,
                paint = innerLight
            )
        }
    }
}

fun Modifier.dotMatrixBackground(
    spacing: Dp = 12.dp,
    dotRadius: Dp = 1.dp,
    dotColor: Color = FieldnoteColors.TextPrimary.copy(alpha = 0.09f)
): Modifier = this.drawBehind {
    val step = spacing.toPx()
    val r = dotRadius.toPx()
    var x = step / 2f
    while (x < size.width) {
        var y = step / 2f
        while (y < size.height) {
            drawCircle(color = dotColor, radius = r, center = Offset(x, y))
            y += step
        }
        x += step
    }
}

@Composable
fun rememberAuroraState(isPlaying: Boolean): Pair<Float, Float> {
    if (FieldnoteColors.ReduceMotion || FieldnoteColors.FrameworkId !in setOf("future", "night", "dark", "maximal")) return 0f to 0f
    val infinite = rememberInfiniteTransition(label = "aurora")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraPhase"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "auroraAlpha"
    )
    return phase to alpha
}

/**
 * 深炭黑胶囊内部流动极光光效（播放时缓缓流淌，暂停时柔和熄灭）
 */
fun Modifier.auroraCapsuleGlow(
    phase: Float,
    alpha: Float,
    cornerRadius: Dp = 22.dp
): Modifier = this.drawBehind {
    if (alpha <= 0.01f) return@drawBehind
    val rad = cornerRadius.toPx()
    val clipShape = Path().apply {
        addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(rad, rad)))
    }
    val angle = phase * 2.0 * PI
    clipPath(clipShape) {
        val c1 = Offset(
            x = size.width * (0.28f + 0.24f * cos(angle).toFloat()),
            y = size.height * (0.35f + 0.30f * sin(angle).toFloat())
        )
        val c2 = Offset(
            x = size.width * (0.72f + 0.20f * sin(angle + 1.2).toFloat()),
            y = size.height * (0.65f + 0.25f * cos(angle + 0.8).toFloat())
        )
        val c3 = Offset(
            x = size.width * (0.50f + 0.30f * cos(angle * 0.7 + 2.4).toFloat()),
            y = size.height * 0.50f
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(FieldnoteColors.AccentLime.copy(alpha = 0.26f * alpha), Color.Transparent),
                center = c1,
                radius = size.width * 0.45f
            ),
            radius = size.width * 0.45f,
            center = c1
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(FieldnoteColors.GlowSecondary.copy(alpha = 0.24f * alpha), Color.Transparent),
                center = c2,
                radius = size.width * 0.42f
            ),
            radius = size.width * 0.42f,
            center = c2
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(FieldnoteColors.GlowTertiary.copy(alpha = 0.18f * alpha), Color.Transparent),
                center = c3,
                radius = size.width * 0.38f
            ),
            radius = size.width * 0.38f,
            center = c3
        )
        // 顶部细微极光高光线
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    FieldnoteColors.AccentLime.copy(alpha = 0.45f * alpha),
                    FieldnoteColors.GlowSecondary.copy(alpha = 0.40f * alpha),
                    Color.Transparent
                )
            ),
            start = Offset(size.width * 0.12f, 1.5f),
            end = Offset(size.width * 0.88f, 1.5f),
            strokeWidth = 2.5f
        )
    }
}

/**
 * 播放页深炭黑圆形主按钮的极光呼吸光环
 */
fun Modifier.auroraRingGlow(
    phase: Float,
    alpha: Float
): Modifier = this.drawBehind {
    if (alpha <= 0.01f) return@drawBehind
    val angle = phase * 2.0 * PI
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = size.minDimension / 2f

    // 柔和外溢光晕
    val glowOffset = Offset(
        x = center.x + cos(angle).toFloat() * 4f,
        y = center.y + sin(angle).toFloat() * 4f
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                FieldnoteColors.AccentLime.copy(alpha = 0.30f * alpha),
                FieldnoteColors.GlowSecondary.copy(alpha = 0.18f * alpha),
                Color.Transparent
            ),
            center = glowOffset,
            radius = radius * 1.48f
        ),
        radius = radius * 1.48f,
        center = glowOffset
    )

    // 贴边流动极光细环
    val ringBrush = Brush.linearGradient(
        colors = listOf(
            FieldnoteColors.AccentLime.copy(alpha = 0.85f * alpha),
            FieldnoteColors.GlowSecondary.copy(alpha = 0.75f * alpha),
            FieldnoteColors.GlowTertiary.copy(alpha = 0.65f * alpha),
            FieldnoteColors.AccentLime.copy(alpha = 0.85f * alpha)
        ),
        start = Offset(
            center.x + cos(angle).toFloat() * radius,
            center.y + sin(angle).toFloat() * radius
        ),
        end = Offset(
            center.x - cos(angle).toFloat() * radius,
            center.y - sin(angle).toFloat() * radius
        )
    )
    drawCircle(
        brush = ringBrush,
        radius = radius - 1.5.dp.toPx(),
        center = center,
        style = Stroke(width = 2.4.dp.toPx())
    )
}


fun Modifier.gridPaperBackground(
    spacing: Dp = 14.dp,
    lineColor: Color = FieldnoteColors.TextPrimary.copy(alpha = 0.07f)
): Modifier = this.drawBehind {
    val step = spacing.toPx()
    var x = step
    while (x < size.width) {
        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

fun Modifier.scanlinesBackground(
    spacing: Dp = 4.dp,
    lineColor: Color = FieldnoteColors.TextPrimary.copy(alpha = 0.06f)
): Modifier = this.drawBehind {
    val step = spacing.toPx()
    var y = 0f
    while (y < size.height) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2f)
        y += step
    }
}

fun Modifier.topoContourBackground(
    lineColor: Color = FieldnoteColors.TextPrimary.copy(alpha = 0.065f)
): Modifier = this.drawBehind {
    val bands = 9
    val strokeW = 1.dp.toPx()
    for (i in 0 until bands) {
        val baseY = size.height * (0.08f + i * 0.11f)
        val path = Path()
        val steps = 28
        for (s in 0..steps) {
            val frac = s.toFloat() / steps
            val x = frac * size.width
            val wave1 = sin(frac * 2.0 * PI + i * 0.65).toFloat() * 14.dp.toPx()
            val wave2 = cos(frac * 3.5 * PI - i * 0.45).toFloat() * 7.dp.toPx()
            val y = baseY + wave1 + wave2
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = strokeW))
    }
}

fun Modifier.starCrosshairBackground(
    spacing: Dp = 28.dp,
    lineColor: Color = FieldnoteColors.TextPrimary.copy(alpha = 0.09f)
): Modifier = this.drawBehind {
    val step = spacing.toPx()
    val arm = 3.2.dp.toPx()
    val strokeW = 1.dp.toPx()
    var row = 0
    var y = step * 0.6f
    while (y < size.height) {
        val offsetX = if (row % 2 == 1) step * 0.5f else 0f
        var x = step * 0.5f + offsetX
        while (x < size.width) {
            drawLine(lineColor, Offset(x - arm, y), Offset(x + arm, y), strokeWidth = strokeW)
            drawLine(lineColor, Offset(x, y - arm), Offset(x, y + arm), strokeWidth = strokeW)
            x += step
        }
        y += step
        row++
    }
}

fun Modifier.lyricPatternBackground(
    style: com.fieldnote.music.core.prefs.LyricBgStyle
): Modifier = when (style) {
    com.fieldnote.music.core.prefs.LyricBgStyle.DOT_MATRIX -> this.dotMatrixBackground()
    com.fieldnote.music.core.prefs.LyricBgStyle.GRID_PAPER -> this.gridPaperBackground()
    com.fieldnote.music.core.prefs.LyricBgStyle.SCANLINES -> this.scanlinesBackground()
    com.fieldnote.music.core.prefs.LyricBgStyle.CLEAN -> this
    com.fieldnote.music.core.prefs.LyricBgStyle.TOPO_CONTOUR -> this.topoContourBackground()
    com.fieldnote.music.core.prefs.LyricBgStyle.STAR_CROSSHAIR -> this.starCrosshairBackground()
}

fun Modifier.playerViewportFrame(
    style: com.fieldnote.music.core.prefs.FrameStyle,
    cornerRadius: Dp = 18.dp,
    glowPhase: Float = 0f
): Modifier = when (style) {
    com.fieldnote.music.core.prefs.FrameStyle.NEU_WHITE -> {
        this.neumorphicPressed(cornerRadius = cornerRadius, depth = 4.dp)
    }
    com.fieldnote.music.core.prefs.FrameStyle.BRUSHED_SILVER -> {
        this.drawBehind {
            val rad = cornerRadius.toPx()
            val metallicBrush = Brush.linearGradient(
                0.0f to Color(0xFFE7ECF0),
                0.22f to Color(0xFFB3BCC6),
                0.46f to Color(0xFFF6F8FA),
                0.72f to Color(0xFF9AA4B0),
                1.0f to Color(0xFFDCE2E8),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            drawRoundRect(
                brush = metallicBrush,
                cornerRadius = CornerRadius(rad, rad)
            )
            // 细微拉丝金属横向反光纹理
            val clipShape = Path().apply {
                addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(rad, rad)))
            }
            clipPath(clipShape) {
                var y = 2f
                while (y < size.height) {
                    val alpha = if ((y.toInt() % 6) == 0) 0.14f else 0.05f
                    drawLine(
                        color = Color.White.copy(alpha = alpha),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += 3.5f
                }
            }
            // CNC 倒角精工边线
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.85f), Color(0xFF6B7480).copy(alpha = 0.55f))
                ),
                cornerRadius = CornerRadius(rad, rad),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
    com.fieldnote.music.core.prefs.FrameStyle.ANODIZED_BLACK -> {
        this.drawBehind {
            val rad = cornerRadius.toPx()
            val blackBrush = Brush.linearGradient(
                colors = listOf(Color(0xFF2D3138), Color(0xFF15171A), Color(0xFF23262C)),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            drawRoundRect(
                brush = blackBrush,
                cornerRadius = CornerRadius(rad, rad)
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.65f))
                ),
                cornerRadius = CornerRadius(rad, rad),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
    com.fieldnote.music.core.prefs.FrameStyle.NEON_GLOW -> {
        this.drawBehind {
            val rad = cornerRadius.toPx()
            val accent = FieldnoteColors.AccentLime
            val pulse = 0.65f + 0.35f * sin(glowPhase * 2.0 * PI).toFloat()
            drawIntoCanvas { canvas ->
                val glowPaint = Paint().apply {
                    asFrameworkPaint().apply {
                        isAntiAlias = true
                        this.style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 4.dp.toPx()
                        color = accent.copy(alpha = 0.45f * pulse).toArgb()
                        maskFilter = BlurMaskFilter(12.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                    }
                }
                canvas.drawRoundRect(
                    left = 2f, top = 2f,
                    right = size.width - 2f, bottom = size.height - 2f,
                    radiusX = rad, radiusY = rad,
                    paint = glowPaint
                )
            }
            drawRoundRect(
                color = if (FieldnoteColors.IsDark) Color(0xFF181B20) else Color(0xFF202328),
                cornerRadius = CornerRadius(rad, rad)
            )
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.9f),
                        FieldnoteColors.GlowSecondary.copy(alpha = 0.7f),
                        accent.copy(alpha = 0.9f)
                    )
                ),
                cornerRadius = CornerRadius(rad, rad),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
    com.fieldnote.music.core.prefs.FrameStyle.FROSTED_ICE -> {
        this.drawBehind {
            val rad = cornerRadius.toPx()
            val iceBase = Brush.linearGradient(
                0.0f to Color(0xCCF0F8FC),
                0.45f to Color(0xB8CFE3EE),
                1.0f to Color(0xCCE5F2F8),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            drawRoundRect(brush = iceBase, cornerRadius = CornerRadius(rad, rad))
            // 冰晶斜向折射光带
            val clipShape = Path().apply {
                addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(rad, rad)))
            }
            clipPath(clipShape) {
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.52f), Color.Transparent)
                    ),
                    start = Offset(size.width * 0.12f, 0f),
                    end = Offset(0f, size.height * 0.36f),
                    strokeWidth = 22.dp.toPx()
                )
            }
            // 冰晶折射精工高光边框
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFF7FD7EA).copy(alpha = 0.6f), Color.White.copy(alpha = 0.85f))
                ),
                cornerRadius = CornerRadius(rad, rad),
                style = Stroke(width = 1.7.dp.toPx())
            )
        }
    }
    com.fieldnote.music.core.prefs.FrameStyle.TITANIUM_GRAY -> {
        this.drawBehind {
            val rad = cornerRadius.toPx()
            val tiBrush = Brush.linearGradient(
                0.0f to Color(0xFF56606B),
                0.35f to Color(0xFF3A424B),
                0.70f to Color(0xFF4D5661),
                1.0f to Color(0xFF2D343C),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height)
            )
            drawRoundRect(brush = tiBrush, cornerRadius = CornerRadius(rad, rad))
            // 钛合金精工倒角边线
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFB5C0CC).copy(alpha = 0.55f), Color(0xFF1A1F25).copy(alpha = 0.75f))
                ),
                cornerRadius = CornerRadius(rad, rad),
                style = Stroke(width = 1.5.dp.toPx())
            )
            // 四角微缩内六角螺丝印记
            val inset = 6.5.dp.toPx()
            val screwR = 2.1.dp.toPx()
            val corners = listOf(
                Offset(inset, inset),
                Offset(size.width - inset, inset),
                Offset(inset, size.height - inset),
                Offset(size.width - inset, size.height - inset)
            )
            corners.forEach { c ->
                drawCircle(color = Color(0xFF23282E), radius = screwR, center = c)
                drawCircle(color = Color(0xFF8C98A6).copy(alpha = 0.55f), radius = screwR, center = c, style = Stroke(width = 0.7.dp.toPx()))
                drawCircle(color = Color(0xFF121519), radius = screwR * 0.45f, center = c)
            }
        }
    }
}
