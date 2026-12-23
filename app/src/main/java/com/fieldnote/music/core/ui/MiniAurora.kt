package com.fieldnote.music.core.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.fieldnote.music.core.theme.FieldnoteColors
import kotlin.math.PI
import kotlin.math.sin

// This effect belongs only to the global mini player. It never samples its cover, controls or text.
@Composable
internal fun Modifier.miniAurora(playing: Boolean): Modifier {
    val stopped = rememberDeskQuiet(FieldnoteColors.ReduceMotion, !playing)
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(stopped) {
        if (!stopped) {
            var last = 0L
            var pressure = 0
            while (pressure < 80) withFrameNanos { now ->
                if (last != 0L) {
                    val delta = (now - last).coerceIn(0, 80_000_000)
                    // Sustained slow frames: keep the last painted frame until playback resumes.
                    pressure = (pressure + if (delta > 42_000_000L) 2 else -1).coerceAtLeast(0)
                    if (pressure < 80) {
                        phase.floatValue = (phase.floatValue + delta * (2 * PI / 18e9)).rem(2 * PI).toFloat()
                    }
                }
                last = now
            }
        }
    }
    return drawWithCache {
        val native = if (Build.VERSION.SDK_INT >= 33) runCatching { auroraBrush(size.width, size.height) }.getOrNull() else null
        val path = Path()
        val gradient = Brush.horizontalGradient(listOf(Color(0xFF13769E), Color(0xFF6073FF),
            Color(0xFF37E7D1), Color(0xFF67F5B2), Color(0xFF6D54D3)))
        onDrawBehind {
            val t = phase.floatValue
            if (native != null) native.invoke(this, t)
            else {
                drawRect(Color(0xFF070D19))
                // API 29–32: two layered light ribbons, reused path, no blur buffer.
                for (band in 0..1) {
                    path.reset()
                    for (step in 0..48) {
                        val x = step / 48f
                        val y = .77f - .18f * sin(x * 6.28f + t + band * 1.6f) -
                            .14f * sin(x * 10.1f - t * 2f) + .12f * band
                        if (step == 0) path.moveTo(0f, size.height * y)
                        else path.lineTo(size.width * x, size.height * y)
                    }
                    drawPath(path, gradient, .12f, style = Stroke(size.height * .62f))
                    drawPath(path, gradient, .16f, style = Stroke(size.height * .28f))
                    drawPath(path, gradient, .26f, style = Stroke(size.height * .052f))
                }
                drawRect(Color.Black, alpha = .21f)
            }
        }
    }
}

@RequiresApi(33)
private fun auroraBrush(width: Float, height: Float): DrawScope.(Float) -> Unit {
    val shader = RuntimeShader(MINI_AURORA)
    shader.setFloatUniform("resolution", width, height)
    val brush = ShaderBrush(shader)
    return { t ->
        shader.setFloatUniform("phase", t)
        drawRect(brush)
    }
}

// Parallax folds with a brighter lower edge and upward wisps. Cap radiance below small type.
private const val MINI_AURORA = """
uniform float2 resolution;
uniform float phase;
half4 main(float2 coord) {
    float2 uv = coord / max(resolution, float2(1.0));
    float x = uv.x;
    float y = uv.y;
    float p = phase;
    float u = x + .023*sin(13.0*x+p*2.0) + .013*y;
    float fold = .72 + .22*sin(6.7*u+p) + .16*sin(10.0*u-2.0*p) + .06*sin(22.0*u+3.0*p);
    float k = y - fold;
    float extra = y - (.55 + .25*sin(7.6*x-p) + .15*cos(11.6*x+p));
    float waves = .53 + .25*sin(74.0*u-p*2.0) + .14*cos(143.0*u+p) + .08*cos(205.0*u+p*3.0);
    float veil = exp(-abs(k)*(k < 0.0 ? 3.1 : 16.0))*(.46+.54*waves);
    float ridge = .10*exp(-abs(k)*38.0);
    float3 polar = mix(float3(.19,.40,1.0),float3(.05,.99,.68),.5+.5*cos(x*5.3-p));
    float3 c = float3(.021,.035,.064) + polar*(.59*veil + ridge);
    c += float3(.36,.19,.74)*exp(-abs(extra)*4.6)*.52;
    float shade = 1.0 - .54*smoothstep(.08,.23,x)*(1.0-smoothstep(.48,.72,x));
    return half4(min(c*shade, float3(.29,.39,.51)),1.0);
}
"""
