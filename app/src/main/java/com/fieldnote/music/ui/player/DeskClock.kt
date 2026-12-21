package com.fieldnote.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDateTime

// Original Fieldnote seven-segment-inspired numerals. A fixed advance prevents
// the seconds from moving the rest of the time display.
private val clockDigits by lazy {
    listOf(
        "M24 4C10 4 5 15 5 29v20c0 14 5 25 19 25s19-11 19-25V29C43 15 38 4 24 4Z",
        "M9 19 27 5v68M10 73h33",
        "M6 22C7 10 15 4 25 4c11 0 18 7 18 18 0 10-4 16-15 27L5 73h39",
        "M5 5h37L19 35h8c10 0 17 8 17 18 0 13-8 21-21 21C12 74 5 68 4 58",
        "M35 73V5h-2L3 53h43",
        "M42 5H10L7 37c5-5 11-7 17-7 12 0 20 8 20 22 0 13-8 22-21 22C13 74 6 69 4 60",
        "M41 16C37 8 33 4 24 4 10 4 4 19 4 44v6c0 15 8 24 20 24 11 0 20-9 20-22s-8-21-20-21C13 31 5 39 4 50",
        "M3 5h41L13 73",
        "M24 4C13 4 7 11 7 21c0 9 7 16 17 16s17-7 17-16C41 11 35 4 24 4ZM24 37C12 37 4 44 4 55s8 19 20 19 20-8 20-19S36 37 24 37Z",
        "M7 62c3 8 9 12 17 12 14 0 20-15 20-39v-8c0-14-8-23-20-23C12 4 4 13 4 26s8 22 20 22 20-9 20-21"
    ).map { requireNotNull(PathParser.createPathFromPathData(it)).asComposePath() }
}

@Composable
internal fun DeskClock(
    wide: Boolean,
    widthLimit: Dp,
    spacing: Dp,
    frameworkId: String
) {
    val owner = LocalLifecycleOwner.current
    val clock by produceState(remember { deskTime(LocalDateTime.now()) }, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = deskTime(LocalDateTime.now())
                delay(value.nextTickMs)
            }
        }
    }
    val stamp = clock.stamp
    val ink = if (frameworkId == "scope") Color(0xFFB5FFCD) else Color(0xFFFAFEFA)
    val pen = if (frameworkId == "brutal") 7.6f else 4.3f
    Column(
        horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            clock.date, color = Color(0xFFD7E3DD), maxLines = 1,
            fontSize = if (widthLimit >= 490.dp) 19.sp else 14.sp, letterSpacing = 1.sp
        )
        Canvas(
            Modifier.widthIn(max = widthLimit).fillMaxWidth().aspectRatio(380f / 80f)
                .semantics { contentDescription = stamp }
        ) {
            scale(size.width / 380f, size.height / 80f, pivot = Offset.Zero) {
                var x = 2f
                for (glyph in stamp) {
                    if (glyph == ':') {
                        drawCircle(ink.copy(alpha = .73f), 3.1f, Offset(x + 6, 26f))
                        drawCircle(ink.copy(alpha = .73f), 3.1f, Offset(x + 6, 56f))
                        x += 24f
                    } else {
                        translate(x, 1f) {
                            drawPath(
                                clockDigits[glyph.digitToInt()], ink,
                                style = Stroke(width = pen, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        x += 56f
                    }
                }
            }
        }
    }
}
