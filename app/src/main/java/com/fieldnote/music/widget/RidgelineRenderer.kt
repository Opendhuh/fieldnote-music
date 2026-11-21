package com.fieldnote.music.widget

import android.graphics.*
import com.fieldnote.music.core.ui.formatMillis
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

object RidgelineRenderer {
    fun render(
        seedKey: String,
        positionMs: Long,
        durationMs: Long,
        widthPx: Int = 880,
        heightPx: Int = 310
    ): Bitmap {
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val progress = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0.0f

        val padX = 28f
        val headerY = 22f
        val pillTop = 34f
        val pillH = 34f
        val topArea = 74f
        val axisY = heightPx - 38f
        val chartW = widthPx - padX * 2f
        val cursorX = padX + chartW * progress

        // 顶部独立技术标语行（永不与时间胶囊重叠）
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#878E99")
            textSize = 20f
            typeface = Typeface.MONOSPACE
            letterSpacing = 0.05f
        }
        canvas.drawText("AUDIO SPECTRAL // 5-TRACK RIDGELINE", padX, headerY, labelPaint)

        // 5 轨连续山脊波形
        val tracks = 5
        val trackSpacing = (axisY - topArea - 10f) / tracks
        val samples = 120
        val seed = seedKey.hashCode()

        val playedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.6f
            color = Color.parseColor("#1C1D1F")
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val upcomingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = Color.parseColor("#C7D0DA")
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (t in 0 until tracks) {
            val baseY = topArea + (t + 1) * trackSpacing
            val path = Path()
            val peakCenter1 = (abs((seed * (t + 3)) % 70) + 15) / 100f
            val peakCenter2 = (abs((seed * (t + 11)) % 75) + 10) / 100f
            val freq = 3f + (t % 3) * 2.5f

            for (i in 0..samples) {
                val u = i.toFloat() / samples
                val x = padX + u * chartW
                val g1 = exp(-((u - peakCenter1) * (u - peakCenter1)) / 0.0045f).toFloat()
                val g2 = exp(-((u - peakCenter2) * (u - peakCenter2)) / 0.008f).toFloat()
                val ripple = if (t == 1 || t == 3) {
                    (0.5f + 0.5f * sin(u * PI * freq * 2.0 + t).toFloat()) * 0.45f
                } else 0.14f
                val amp = (g1 * 0.9f + g2 * 0.65f + ripple * 0.5f).coerceIn(0f, 1.35f)
                val y = baseY - amp * (trackSpacing * 0.85f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }

            canvas.save()
            canvas.clipRect(0f, 0f, cursorX, heightPx.toFloat())
            canvas.drawPath(path, playedPaint)
            canvas.restore()

            canvas.save()
            canvas.clipRect(cursorX, 0f, widthPx.toFloat(), heightPx.toFloat())
            canvas.drawPath(path, upcomingPaint)
            canvas.restore()
        }

        // 底部时间轴线与精细刻度
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C5CED8")
            strokeWidth = 2.2f
        }
        canvas.drawLine(padX, axisY, widthPx - padX, axisY, axisPaint)

        val ticks = 28
        for (i in 0..ticks) {
            val tx = padX + (i.toFloat() / ticks) * chartW
            val h = if (i % 7 == 0) 11f else 5f
            canvas.drawLine(tx, axisY, tx, axisY + h, axisPaint)
        }

        val timeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 21f
            typeface = Typeface.MONOSPACE
        }
        canvas.drawText("00:00", padX, heightPx - 6f, timeTextPaint)
        val totalText = formatMillis(durationMs)
        val totalW = timeTextPaint.measureText(totalText)
        canvas.drawText(totalText, widthPx - padX - totalW, heightPx - 6f, timeTextPaint)

        // 竖向游标线
        val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1C1D1F")
            strokeWidth = 2.8f
        }
        canvas.drawLine(cursorX, pillTop + pillH, cursorX, axisY, cursorPaint)

        // 底部酸橙绿圆环
        val ringFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D4F542")
            style = Paint.Style.FILL
        }
        val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1C1D1F")
            style = Paint.Style.STROKE
            strokeWidth = 2.8f
        }
        canvas.drawCircle(cursorX, axisY, 8.5f, ringFill)
        canvas.drawCircle(cursorX, axisY, 8.5f, ringStroke)

        // 顶部深炭黑时间胶囊（位于标语正下方，绝不遮挡文字）
        val curText = formatMillis(positionMs)
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
        }
        val pillW = pillTextPaint.measureText(curText) + 46f
        val pillLeft = (cursorX - pillW / 2f).coerceIn(padX, widthPx - padX - pillW)
        val pillRect = RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1C1D1F") }
        canvas.drawRoundRect(pillRect, 99f, 99f, pillBg)
        canvas.drawCircle(pillLeft + 16f, pillTop + pillH / 2f, 5f, ringFill)
        canvas.drawText(curText, pillLeft + 30f, pillTop + pillH - 9f, pillTextPaint)

        return bmp
    }
}
