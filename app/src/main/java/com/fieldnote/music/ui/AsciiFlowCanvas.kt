package com.fieldnote.music.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * MK-I 动态彩色 ASCII 流场画布
 * - 默认内置「风吹草浪」自然光影预设
 * - 支持传入任意 Bitmap，将静态图实时转为会随风流动的彩色 ASCII
 * - 放歌时风速轻快，暂停时自动切换为柔和微风
 */
@Composable
fun AsciiFlowCanvas(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    sourceBitmap: Bitmap? = null,
    cellSize: Dp = 10.dp
) {
    var phase by remember { mutableFloatStateOf(0f) }
    val currentIsPlaying by rememberUpdatedState(isPlaying)

    // 平滑推进风场时间，播放/暂停切换时不会跳帧
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    val speed = if (currentIsPlaying) 1.45f else 0.38f
                    phase += dt * speed
                }
                lastNanos = frameNanos
            }
        }
    }

    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        }
    }

    val ramp = " .,:;-=+*#%@"

    Canvas(modifier = modifier) {
        val stepPx = cellSize.toPx().coerceAtLeast(16f)
        val cols = (size.width / (stepPx * 0.72f)).toInt().coerceAtLeast(1)
        val rows = (size.height / stepPx).toInt().coerceAtLeast(1)

        textPaint.textSize = stepPx * 0.92f
        val fontMetrics = textPaint.fontMetrics
        val baselineOffset = -(fontMetrics.ascent + fontMetrics.descent) / 2f

        val colWidth = size.width / cols
        val rowHeight = size.height / rows
        val t = phase

        val native = drawContext.canvas.nativeCanvas
        val bmp = sourceBitmap

        for (r in 0 until rows) {
            val ny = r.toFloat() / rows
            val centerY = r * rowHeight + rowHeight / 2f + baselineOffset

            for (c in 0 until cols) {
                val nx = c.toFloat() / cols
                val centerX = c * colWidth + colWidth / 2f

                val wave1 = sin(nx * 5.8f - t * 1.6f + ny * 2.4f)
                val wave2 = cos(nx * 3.1f + ny * 4.5f - t * 1.1f)
                val gust = sin((nx + ny) * 2.2f - t * 0.7f)
                val wind = (wave1 * 0.50f + wave2 * 0.32f + gust * 0.18f)

                val lum: Float
                val rgb: Int

                if (bmp != null && !bmp.isRecycled) {
                    val sampleX = ((nx + wind * 0.015f).coerceIn(0f, 0.999f) * bmp.width).toInt()
                    val sampleY = ((ny + wave2 * 0.01f).coerceIn(0f, 0.999f) * bmp.height).toInt()
                    val pixel = bmp.getPixel(sampleX, sampleY)
                    val red = AndroidColor.red(pixel)
                    val green = AndroidColor.green(pixel)
                    val blue = AndroidColor.blue(pixel)
                    val baseLum = (0.299f * red + 0.587f * green + 0.114f * blue) / 255f
                    lum = (baseLum + wind * 0.12f).coerceIn(0f, 1f)
                    rgb = pixel
                } else {
                    val ridge = (wind * 0.5f + 0.5f).coerceIn(0f, 1f)
                    lum = (ridge * 0.78f + ny * 0.22f).coerceIn(0.08f, 1f)

                    val red = (28 + ridge * ridge * 195 + ny * 18).toInt().coerceIn(0, 255)
                    val green = (92 + ridge * 148 + ny * 15).toInt().coerceIn(0, 255)
                    val blue = (38 + (1f - ridge) * 42).toInt().coerceIn(0, 255)
                    rgb = AndroidColor.rgb(red, green, blue)
                }

                val charIdx = (lum * (ramp.length - 1)).toInt().coerceIn(0, ramp.length - 1)
                val ch = ramp[charIdx]
                if (ch != ' ') {
                    textPaint.color = rgb
                    textPaint.alpha = (115 + lum * 140).toInt().coerceIn(80, 255)
                    native.drawText(ch.toString(), centerX, centerY, textPaint)
                }
            }
        }
    }
}

@Composable
fun rememberAsciiBitmap(path: String?): Bitmap? {
    val state by produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, opts)
                    val maxDim = maxOf(opts.outWidth, opts.outHeight)
                    var sample = 1
                    while (maxDim / sample > 240) sample *= 2
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
                        inSampleSize = sample
                    })
                }.getOrNull()
            }
        }
    }
    return state
}