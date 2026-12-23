package com.fieldnote.music.ui.voidglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.ui.SeekGesture

@Stable
class GlassPulse {
    var clean by mutableStateOf(false)
    internal var active by mutableStateOf(false)
    internal var impulse by mutableStateOf(Impulse())
    internal var offset by mutableFloatStateOf(0f)
    fun triggerPulse(intensity: Float = 1f) {
        if (active) impulse = impulse.fire(System.nanoTime(), intensity)
    }
}

val LocalGlassPulse = staticCompositionLocalOf { GlassPulse() }
private val ice = Color(0xFF1EA8FF)
private val ember = Color(0xFFFF5A14)

@Composable
internal fun OpticalMarks() {
    val pulse = LocalGlassPulse.current
    if (pulse.clean) return
    Canvas(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)) {
        val kick = pulse.offset
        translate(2f * kick, -1.2f * kick) {
            for (i in 0..3) {
                val left = i % 2 == 0
                val color = (if (left) ice else ember).copy(alpha = .82f)
                val center = Offset(if (left) 0f else size.width, if (i < 2) 0f else size.height)
                val x = Offset(4.dp.toPx(), 0f)
                val y = Offset(0f, x.x)
                drawLine(color, center - x, center + x, 1f)
                drawLine(color, center - y, center + y, 1f)
            }
        }
    }
}

@Composable
fun OpticalProgress(
    fraction: Float, onSeek: (Float) -> Unit, modifier: Modifier = Modifier, onScrub: (Float?) -> Unit = {},
    enabled: Boolean = true
) {
    val pulse = LocalGlassPulse.current
    val seek by rememberUpdatedState(onSeek)
    val scrub by rememberUpdatedState(onScrub)
    val gesture = remember { SeekGesture() }
    var preview by remember { mutableStateOf<Float?>(null) }
    val update: (Float?) -> Unit = remember { { v -> preview = v; scrub(v) } }
    val value = (preview ?: fraction).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
    val touch = if (!enabled) Modifier else Modifier.progressSemantics(value)
        .semantics {
            contentDescription = "播放进度"
            setProgress { seek(it.coerceIn(0f, 1f)); true }
        }
        .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragCancel = { gesture.cancel(update) },
                onDragEnd = { gesture.finish(seek, update) }
            ) { change, _ ->
                change.consume()
                gesture.move(change.position.x, size.width, update)
            }
        }
    Canvas(modifier.fillMaxWidth().height(42.dp).then(touch)) {
        val kick = pulse.offset
        translate(2 * kick, -1.2f * kick) {
            val dy = Offset(0f, 3.5.dp.toPx())
            val start = Offset(0f, center.y)
            val end = Offset(size.width, center.y)
            val dot = Offset(size.width * value, center.y)
            drawLine(Color(0x668AAACF), start, end, 1f)
            drawLine(Color(0xAAC4DBF9), start - dy, start + dy, 1f)
            drawLine(Color(0xAAC4DBF9), end - dy, end + dy, 1f)
            if (dot.x > 0f) drawLine(Brush.horizontalGradient(0f to ice, .7f to Color(0xFF5CE1FF),
                1f to ember, endX = dot.x), start, dot, 1f)
            val r = 9.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(ember, Color.Transparent), dot, r), r, dot)
            drawCircle(Color(0xFFFFE3BB), 2.dp.toPx(), dot)
        }
    }
}
