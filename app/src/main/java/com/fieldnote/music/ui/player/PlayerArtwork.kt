package com.fieldnote.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fieldnote.music.core.prefs.AppearanceConfig
import com.fieldnote.music.core.prefs.CoverStyle
import com.fieldnote.music.core.prefs.FrameStyle
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.theme.neumorphicRaised
import com.fieldnote.music.core.theme.playerViewportFrame
import com.fieldnote.music.domain.model.Track
import kotlin.math.cos
import kotlin.math.sin

/** Cover and lyrics must use exactly the same frame and inner inset. */
@Composable
internal fun Modifier.playingFrame(appearance: AppearanceConfig, playing: Boolean): Modifier {
    if (appearance.followFrame && appearance.followCover) return this
    val phase = if (!Colors.ReduceMotion && playing && appearance.frameStyle == FrameStyle.NEON_GLOW)
        spinAngle(true, 55f).value / 360f else 0f
    return playerViewportFrame(appearance.frameStyle, 14.dp, phase).padding(9.dp)
}

/** Shared between the playing surface and the actual appearance preview. */
@Composable
fun PlayerArtwork(
    track: Track,
    appearance: AppearanceConfig,
    playing: Boolean,
    progress: Float,
    number: Int = 1,
    modifier: Modifier = Modifier
) {
    val id = appearance.framework.id
    val cover = appearance.coverStyle
    val custom = !appearance.followCover
    val idx = number.coerceAtLeast(1).toString().padStart(2, '0')
    Box(modifier.playingFrame(appearance, playing), contentAlignment = Alignment.Center) {
        when {
            !custom && id == "construct" -> ConstructSleeve(track, idx)
            !custom && id == "maximal" -> MaximalSleeve(track)
            !custom && id == "future" -> OrbitSleeve(track, progress)
            cover == CoverStyle.VINYL_RECORD -> Turntable(track, playing)
            cover == CoverStyle.TRANSPARENT_CD -> CompactDisc(track, playing)
            cover == CoverStyle.CASSETTE_DECK -> Cassette(track, playing, progress)
            cover == CoverStyle.FIELD_POLAROID -> PhotoPrint(track, id == "night", idx)
            else -> SquareSleeve(track, if (custom) "custom" else id, idx)
        }
    }
}

@Composable
private fun Album(track: Track, modifier: Modifier) {
    Box(modifier.background(Colors.SurfaceRecessed), contentAlignment = Alignment.Center) {
        // Local files may have no artwork. The fallback also covers image load errors.
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension
            repeat(15) {
                drawCircle(Colors.AccentInk.copy(alpha = .45f), r * (.16f + it * .025f),
                    Offset(r * .38f, r * .40f), style = Stroke(r * .004f))
            }
            drawCircle(Colors.AccentInk, r * .1f, Offset(r * .38f, r * .40f))
        }
        Text(track.title.take(2), fontWeight = FontWeight.Black, color = Colors.TextPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp), maxLines = 1)
        AsyncImage(track.coverUrl, track.title, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun BoxScope.SquareSleeve(track: Track, id: String, idx: String) {
    val matte = Colors.TextPrimary
    val frame = when (id) {
        "neu" -> Modifier.fillMaxSize(.91f).neumorphicPressed(cornerRadius = 32.dp)
            .padding(10.dp).neumorphicRaised(21.dp).padding(5.dp).clip(RoundedCornerShape(18.dp))
        "alloy" -> Modifier.fillMaxSize(.97f).background(Color(0xff373b40), RoundedCornerShape(9.dp))
            .padding(13.dp).clip(RoundedCornerShape(3.dp))
        "brutal" -> Modifier.fillMaxSize(.94f).drawBehind {
            if (!Colors.ReduceMotion) drawRect(matte, Offset(5.dp.toPx(), 5.dp.toPx()), size)
        }.border(4.dp, matte).padding(4.dp)
        "graphite" -> Modifier.fillMaxSize().padding(7.dp)
        else -> Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
    }
    Album(track, frame)
    if (id == "alloy" || id == "graphite") {
        Canvas(Modifier.fillMaxSize(if (id == "alloy") .97f else 1f)) {
            repeat(4) {
                rotate(it * 90f) {
                    if (id == "alloy") {
                        val screw = Offset(6.dp.toPx(), 6.dp.toPx())
                        drawCircle(Color(0xffb3bbc0), 2.9.dp.toPx(), screw)
                        drawLine(Color.DarkGray, screw - Offset(3f, 3f), screw + Offset(3f, 3f), 1.25f)
                    } else {
                        drawLine(matte, Offset.Zero, Offset(12.dp.toPx(), 0f), 1.dp.toPx())
                        drawLine(matte, Offset.Zero, Offset(0f, 12.dp.toPx()), 1.dp.toPx())
                    }
                }
            }
        }
    }
    if (id == "brutal") Text("TRK / $idx", color = Color.Black, fontWeight = FontWeight.Black,
        fontFamily = FontFamily.Monospace, fontSize = 14.sp,
        modifier = Modifier.align(Alignment.TopStart).padding(22.dp)
            .background(Color(0xffdfff37)).border(2.dp, Color.Black).padding(6.dp))
}

@Composable
private fun spinAngle(running: Boolean, degreesPerSecond: Float): State<Float> {
    val result = remember { mutableFloatStateOf(0f) }
    val animate = running && !Colors.ReduceMotion
    LaunchedEffect(animate, degreesPerSecond) {
        if (!animate) return@LaunchedEffect
        var before = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - before).coerceIn(0L, 100_000_000L) / 1e9f
            before = now
            result.floatValue = (result.floatValue + degreesPerSecond * dt) % 360f
        }
    }
    return result
}

@Composable
private fun BoxScope.Turntable(track: Track, playing: Boolean) {
    val angle = spinAngle(playing, 24f)
    val arm by animateFloatAsState(if (playing) 18f else 3f,
        tween(if (Colors.ReduceMotion) 0 else 300), label = "tonearm")
    Box(Modifier.fillMaxSize(.9f).neumorphicPressed(260.dp).padding(11.dp)
        .graphicsLayer { rotationZ = angle.value }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension / 2
            drawCircle(Brush.sweepGradient(listOf(Color(0xff08090a), Color(0xff4c535a),
                Color(0xff101218), Color.Black, Color(0xff586067), Color(0xff101115), Color(0xff08090a))))
            repeat(32) {
                drawCircle(Color.Black.copy(alpha = .46f), r * (.55f + it * .014f), style = Stroke(.75.dp.toPx()))
            }
        }
        Album(track, Modifier.fillMaxSize(.57f).clip(CircleShape))
        Box(Modifier.size(15.dp).background(Colors.SurfaceRaised, CircleShape)
            .border(2.dp, Colors.ShadowDark, CircleShape))
    }
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val pivot = Offset(w * .927f, w * .133f)
        rotate(arm, pivot) {
            val tip = pivot + Offset(0f, w * .44f)
            drawLine(Color.Black.copy(alpha = .35f), pivot, tip, .042f * w, StrokeCap.Round)
            drawLine(Color(0xffb7b9bd), pivot, tip, .022f * w, StrokeCap.Round)
            drawLine(Color.White, pivot, tip, .005f * w)
            drawLine(Color(0xff565a66), tip, tip + Offset(-.035f * w, .09f * w), w * .055f)
            drawCircle(Colors.AccentLime, w * .015f, tip + Offset(-.035f * w, .09f * w))
        }
        drawCircle(Color(0xff676b78), .054f * w, pivot)
        drawCircle(Color(0xff191b20), .044f * w, pivot)
        drawCircle(Color(0xffb6b9c2), .021f * w, pivot)
    }
}

@Composable
private fun BoxScope.CompactDisc(track: Track, playing: Boolean) {
    val angle = spinAngle(playing, 31f)
    Canvas(Modifier.matchParentSize()) {
        if (!Colors.ReduceMotion) repeat(22) {
            drawCircle(Colors.AccentInk.copy(alpha = .10f), size.width * it / 26,
                Offset(center.x, size.height * .78f), style = Stroke(1.dp.toPx()))
        }
        drawCircle(Brush.sweepGradient(listOf(Color(0xffb4dbe6), Color.White, Color(0xff94cddd),
            Color(0xffd8f5f9), Color.White, Color(0xffb4dbe6))), size.width * .46f)
        drawCircle(Color.White, size.width * .44f, style = Stroke(3.dp.toPx()))
    }
    Album(track, Modifier.fillMaxSize(.81f).graphicsLayer { rotationZ = angle.value }.clip(CircleShape))
    Canvas(Modifier.matchParentSize()) {
        val r = size.minDimension / 2
        if (!Colors.ReduceMotion) drawCircle(Brush.sweepGradient(listOf(
            Color.Transparent, Color(0x609defe0), Color.Transparent, Color(0x779ba7ef),
            Color.Transparent, Color(0x66cee8ff), Color.Transparent)), r * .89f)
        drawCircle(Color(0x88e8eef2), r * .23f)
        drawCircle(Color.White, r * .21f, style = Stroke(1.dp.toPx()))
        drawCircle(Color(0xffdcf3f8), r * .14f)
    }
}

@Composable
private fun BoxScope.Cassette(track: Track, playing: Boolean, progress: Float) {
    val angle = spinAngle(playing, 103f)
    val rightAngle = spinAngle(playing, 86f)
    val base = Color(0xff18201d)
    if (!Colors.ReduceMotion) Canvas(Modifier.matchParentSize()) {
        repeat(15) {
            val x = it * size.width / 14
            drawLine(Colors.AccentInk.copy(alpha = .09f), Offset(x, 0f), Offset(x, size.height))
            drawLine(Colors.AccentInk.copy(alpha = .09f), Offset(0f, x), Offset(size.width, x))
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(1.38f).shadow(5.dp, RoundedCornerShape(12.dp))
        .background(Brush.linearGradient(listOf(Color(0xff414c49), base))).padding(9.dp)) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(.84f).clip(RoundedCornerShape(7.dp))
            .background(Color(0xffefeada))) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                listOf(Color(0xff66d693), base, Color(0xff87c75b), base).forEachIndexed { i, color ->
                    val dy = i * h * .081f
                    drawLine(color, Offset(0f, h * .66f + dy), Offset(w, h * .41f + dy), h * .09f)
                }
                val cy = h * .685f
                val r = h * .14f
                drawLine(Color.Black, Offset(w * .24f, cy), Offset(w * .76f, cy), r * 2.45f, StrokeCap.Round)
                drawLine(Color(0xff685243), Offset(w * .24f, cy), Offset(w * .76f, cy), r * 1.4f)
                repeat(2) { side ->
                    val hub = Offset(w * (if (side == 0) .24f else .76f), cy)
                    val unwound = if (side == 0) 1f - progress else progress
                    drawCircle(Color(0xff30251c), r * (.91f + .28f * unwound), hub)
                    drawCircle(Color(0xffd9ddd3), r * .82f, hub)
                    drawCircle(base, r * .60f, hub)
                    rotate(if (side == 0) angle.value else rightAngle.value, hub) {
                        repeat(6) { n ->
                            rotate(n * 60f, hub) {
                                drawLine(if (n == 0) Color(0xff77db95) else Color.White,
                                    hub + Offset(.33f * r, 0f), hub + Offset(.66f * r, 0f), r * .17f)
                            }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().fillMaxHeight(.47f).padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.Center) {
                Text("A   /   FIELDNOTE   C90    ·    ${track.source.tag}", color = base, fontSize = 11.sp,
                    lineHeight = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                Text("${track.title}   ${track.artist}", color = base, fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, lineHeight = 22.sp)
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val h = size.height
            val w = size.width
            drawPath(Path().apply {
                moveTo(w * .21f, h * .86f)
                lineTo(w * .79f, h * .86f)
                lineTo(w * .84f, h)
                lineTo(w * .16f, h)
                close()
            }, Color(0xff48504a))
            repeat(4) { i -> drawCircle(base, w * .012f, Offset(w * (.27f + .153f * i), h * .94f)) }
        }
    }
}

@Composable
private fun BoxScope.PhotoPrint(track: Track, night: Boolean, idx: String) {
    val quiet = Colors.ReduceMotion
    if (night && !quiet) Canvas(Modifier.matchParentSize()) {
        var prev = Offset.Zero
        repeat(105) { i ->
            val p = Offset(center.x * (1f + sin(i * 23f)), center.y * (1f + cos(i * 42f)))
            drawCircle(Colors.AccentInk, (.48f + (i % 4) * .21f).dp.toPx(), p)
            if (i > 0 && (p - prev).getDistance() < size.width * .24f) {
                drawLine(Colors.AccentInk.copy(alpha = .4f), prev, p, .65.dp.toPx())
            }
            prev = p
        }
    }
    Column(Modifier.fillMaxWidth(if (night) .8f else .85f).aspectRatio(.88f)
        .rotate(if (night || quiet) 0f else -3f).shadow(5.dp)
        .background(Color(0xfffffcf0)).padding(9.dp)) {
        Album(track, Modifier.fillMaxWidth().weight(1f))
        Text(if (night) "✦   FIELDNOTE  /  OBSERVATORY" else "Field recording     /     No. $idx",
            color = Color(0xff39302e), maxLines = 1, fontStyle = if (night) FontStyle.Normal else FontStyle.Italic,
            fontFamily = if (night) FontFamily.Monospace else FontFamily.Serif, fontSize = 12.sp,
            modifier = Modifier.padding(top = 5.dp))
    }
    if (!night && !quiet) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth(.30f)
        .aspectRatio(4.3f).rotate(-6f).background(Color(0xb8dbc598)))
}

@Composable
private fun BoxScope.OrbitSleeve(track: Track, progress: Float) {
    val played = progress.coerceIn(0f, 1f)
    Canvas(Modifier.matchParentSize()) {
        val r = size.minDimension * .46f
        val ink = Colors.AccentInk
        val violet = Color(0xffa299ff)
        if (!Colors.ReduceMotion) drawCircle(
            Brush.radialGradient(listOf(violet.copy(alpha = .60f), Color.Transparent), radius = r), r)
        drawCircle(violet, r * .88f, style = Stroke(1.dp.toPx()))
        drawCircle(Colors.TextSecondary.copy(alpha = .35f), r, style = Stroke(2.dp.toPx()))
        repeat(120) { i ->
            rotate(i * 3f) {
                drawLine(Colors.TextSecondary.copy(alpha = .65f),
                    center + Offset(r * 1.03f, 0f),
                    center + Offset(r * (if (i % 10 == 0) 1.085f else 1.055f), 0f), 1.dp.toPx())
            }
        }
        rotate(-135f) {
            drawArc(Brush.sweepGradient(listOf(ink, violet, ink)), 0f, played * 360f, false,
                center - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            rotate(played * 360f) {
                val head = center + Offset(r, 0f)
                drawCircle(ink.copy(alpha = .35f), 9.dp.toPx(), head)
                drawCircle(ink, 5.dp.toPx(), head)
            }
        }
    }
    Album(track, Modifier.fillMaxSize(.75f).clip(CircleShape).border(1.dp, Colors.TextPrimary, CircleShape))
}

@Composable
private fun BoxScope.ConstructSleeve(track: Track, idx: String) {
    val accent = Colors.AccentLime
    val ink = Colors.TextPrimary
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        drawPath(Path().apply {
            moveTo(0f, w * .64f)
            lineTo(w, w * .02f)
            lineTo(w, w * .60f)
            lineTo(0f, w * .95f)
            close()
        }, accent)
    }
    Album(track, Modifier.fillMaxSize(.81f).offset(y = (-8).dp)
        .clip(CircleShape).border(6.dp, ink, CircleShape))
    Text("FIELDNOTE   /   VOL. $idx", color = Colors.OriginalCanvasBase, fontSize = 13.sp,
        fontWeight = FontWeight.Black, maxLines = 1, letterSpacing = 1.6.sp,
        modifier = Modifier.align(Alignment.BottomEnd).offset(y = (-34).dp).rotate(-16f)
            .background(ink).padding(horizontal = 17.dp, vertical = 7.dp))
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        drawPath(Path().apply {
            moveTo(0f, w * .68f)
            lineTo(w * .55f, w * .60f)
            lineTo(0f, w * .87f)
            close()
        }, accent)
        drawLine(ink, Offset(0f, .74f * w), Offset(.29f * w, .65f * w), .04f * w)
    }
}

@Composable
private fun BoxScope.MaximalSleeve(track: Track) {
    val gold = Color(0xFFC69332)
    val deepGold = Color(0xFF9C6D1E)
    val burgundy = Color(0xFF7D1B3D)
    val rose = Color(0xFFC9607E)
    val celadon = Color(0xFF478E87)
    val pearl = Color(0xFFFFFCF5)
    val quiet = Colors.ReduceMotion
    val reveal = remember(track.id) { Animatable(if (quiet) 1f else 0f) }
    LaunchedEffect(track.id, quiet) {
        if (quiet) reveal.snapTo(1f) else reveal.animateTo(1f, tween(520))
    }
    val stage = RoundedCornerShape(22.dp)
    Box(
        Modifier.matchParentSize().clip(stage)
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFFFFFEF9), Color(0xFFF6EFE2), Color(0xFFEBE0CE))
                )
            )
            .border(2.5.dp, gold, stage)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // 1. Subtle Versailles champagne-gold damask ogee tapestry lattice on pearl porcelain
            if (!quiet) {
                val cols = 6
                val rows = 6
                val cw = w / cols
                val ch = h / rows
                for (r in -1..rows) {
                    for (c in -1..cols) {
                        val ox = c * cw + (if (r % 2 == 0) 0f else cw * .5f)
                        val oy = r * ch
                        drawPath(Path().apply {
                            moveTo(ox, oy - ch * .48f)
                            cubicTo(ox + cw * .36f, oy - ch * .18f, ox + cw * .36f, oy + ch * .18f, ox, oy + ch * .48f)
                            cubicTo(ox - cw * .36f, oy + ch * .18f, ox - cw * .36f, oy - ch * .18f, ox, oy - ch * .48f)
                            close()
                        }, gold.copy(alpha = .16f), style = Stroke(w * .003f))
                    }
                }
            }

            // 2. Draped Baroque burgundy velvet opera swags contrasting against the pearl salon
            repeat(2) { side ->
                fun x(f: Float) = w * if (side == 0) f else (1f - f)
                val swag = Path().apply {
                    moveTo(x(0f), 0f)
                    lineTo(x(.44f), 0f)
                    cubicTo(x(.34f), h * .14f, x(.18f), h * .20f, x(.04f), h * .24f)
                    lineTo(x(0f), h * .28f)
                    close()
                }
                drawPath(swag, burgundy.copy(alpha = .90f))
                drawPath(Path().apply {
                    moveTo(x(.44f), 0f)
                    cubicTo(x(.34f), h * .14f, x(.18f), h * .20f, x(.04f), h * .24f)
                }, Color(0xFFE5BD62), style = Stroke(w * .0075f))
                drawPath(Path().apply {
                    moveTo(x(.38f), 0f)
                    cubicTo(x(.29f), h * .11f, x(.15f), h * .16f, x(.03f), h * .19f)
                }, rose.copy(alpha = .62f), style = Stroke(w * .0035f))
                // Hanging golden opera tassel
                val tx = x(.058f)
                drawLine(deepGold, Offset(tx, h * .235f), Offset(tx, h * .315f), w * .0055f)
                drawCircle(gold, w * .011f, Offset(tx, h * .242f))
                drawPath(Path().apply {
                    moveTo(tx, h * .308f); lineTo(tx - w * .016f, h * .355f); lineTo(tx + w * .016f, h * .355f); close()
                }, gold)
            }

            // 3. Inner Rococo gilded filigree frame + delicate gold & rose bead border
            val pad = w * .038f
            drawRoundRect(
                gold.copy(alpha = .78f), Offset(pad, pad), Size(w - 2 * pad, h - 2 * pad),
                androidx.compose.ui.geometry.CornerRadius(w * .045f, w * .045f),
                style = Stroke(w * .0045f)
            )
            for (k in 0..11) {
                val py = h * (.18f + k * .058f)
                val bead = if (k % 2 == 0) gold else rose.copy(alpha = .85f)
                drawCircle(bead, w * .0055f, Offset(pad, py))
                drawCircle(bead, w * .0055f, Offset(w - pad, py))
            }
            // Concave Rococo shell flourishes in the bottom corners
            repeat(2) { side ->
                fun x(f: Float) = w * if (side == 0) f else (1f - f)
                val origin = Offset(x(.04f), h * .96f)
                repeat(5) { i ->
                    val a = Math.toRadians((if (side == 0) -78.0 else -102.0) + (if (side == 0) 1 else -1) * i * 16.0)
                    val len = w * (.095f - kotlin.math.abs(i - 2) * .012f)
                    val tip = Offset(origin.x + cos(a).toFloat() * len, origin.y + sin(a).toFloat() * len)
                    drawLine(deepGold.copy(alpha = .75f), origin, tip, w * .0045f)
                    drawCircle(rose.copy(alpha = .85f), w * .006f, tip)
                }
            }
        }
    }

    // Versailles gilded & pearled arched mirror frame holding the album artwork
    val arch = RoundedCornerShape(48, 48, 6, 6)
    Album(
        track,
        Modifier.fillMaxWidth(.67f).fillMaxHeight(.74f)
            .clip(arch)
            .border(2.5.dp, gold, arch).padding(3.dp)
            .border(1.2.dp, pearl, arch).padding(2.5.dp)
            .border(1.5.dp, deepGold, arch).padding(2.dp)
            .clip(arch)
    )

    // Foreground Baroque & Rococo gilded scrollwork, rocaille shell crown, cameos & hanging pearl swags
    if (!quiet) Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        val s = reveal.value.coerceIn(0f, 1f)

        fun cameoOval(c: Offset, rx: Float, ry: Float, fill: Color) {
            drawOval(fill, c - Offset(rx, ry), Size(2 * rx, 2 * ry))
            drawOval(deepGold, c - Offset(rx, ry), Size(2 * rx, 2 * ry), style = Stroke(w * .0055f))
            drawOval(pearl.copy(alpha = .88f), c - Offset(rx * .72f, ry * .72f), Size(1.44f * rx, 1.44f * ry), style = Stroke(w * .003f))
        }

        // 1. Rocaille Shell Cartouche Crown perched at the apex of the gilded arch
        val crown = Offset(center.x, h * .115f)
        repeat(9) { i ->
            val ang = Math.toRadians(-158.0 + i * 17.0)
            val len = w * (.082f - kotlin.math.abs(i - 4) * .008f) * s
            val tip = Offset(crown.x + cos(ang).toFloat() * len, crown.y + sin(ang).toFloat() * len)
            drawLine(if (i % 2 == 0) deepGold else rose, crown, tip, w * .006f, StrokeCap.Round)
            drawCircle(gold, w * .0075f * s, tip)
        }
        // Symmetrical C-scroll wings flanking the shell crown
        repeat(2) { side ->
            val dir = if (side == 0) -1f else 1f
            drawPath(Path().apply {
                moveTo(crown.x + dir * w * .04f, crown.y - h * .005f)
                cubicTo(
                    crown.x + dir * w * .15f * s, crown.y - h * .07f * s,
                    crown.x + dir * w * .24f * s, crown.y + h * .02f * s,
                    crown.x + dir * w * .17f * s, crown.y + h * .045f * s
                )
                cubicTo(
                    crown.x + dir * w * .13f * s, crown.y + h * .055f * s,
                    crown.x + dir * w * .12f * s, crown.y + h * .018f * s,
                    crown.x + dir * w * .15f * s, crown.y + h * .015f * s
                )
            }, deepGold, style = Stroke(w * .0065f, cap = StrokeCap.Round))
            // Gold & rose bead swag curving down from crown to side scrolls
            for (k in 1..4) {
                val t = k / 5f
                val px = crown.x + dir * w * (.09f + t * .19f) * s
                val py = crown.y + h * (.01f + kotlin.math.sin(t * 3.14159f) * .032f)
                drawCircle(if (k % 2 == 0) gold else rose, w * .006f * s, Offset(px, py))
            }
        }
        cameoOval(crown, w * .032f * s, w * .038f * s, burgundy)
        drawCircle(pearl, w * .009f * s, crown)

        // 2. Symmetrical Baroque Acanthus S-Scrolls & Cameo Medallions along left & right sides
        repeat(2) { side ->
            fun x(f: Float) = w * if (side == 0) f else (1f - f)
            val dir = if (side == 0) 1f else -1f

            // Upper-to-mid gilded S-scroll volute
            drawPath(Path().apply {
                moveTo(x(.145f), h * .30f)
                cubicTo(x(.025f), h * .35f, x(.030f), h * .50f, x(.130f), h * .54f)
                cubicTo(x(.040f), h * .60f, x(.035f), h * .76f, x(.150f), h * .82f)
            }, deepGold.copy(alpha = .92f), style = Stroke(w * .0075f, cap = StrokeCap.Round))

            // Fine inner Rococo gold filigree echo curve
            drawPath(Path().apply {
                moveTo(x(.135f), h * .33f)
                cubicTo(x(.050f), h * .37f, x(.055f), h * .49f, x(.122f), h * .54f)
                cubicTo(x(.060f), h * .60f, x(.055f), h * .74f, x(.140f), h * .80f)
            }, gold.copy(alpha = .78f), style = Stroke(w * .0038f, cap = StrokeCap.Round))

            // Curled volute spirals branching off the scroll
            for (vy in listOf(.41f, .67f)) {
                val anchor = Offset(x(.078f), h * vy)
                drawPath(Path().apply {
                    moveTo(anchor.x, anchor.y)
                    cubicTo(
                        anchor.x + dir * w * .055f * s, anchor.y - h * .045f * s,
                        anchor.x + dir * w * .075f * s, anchor.y + h * .025f * s,
                        anchor.x + dir * w * .038f * s, anchor.y + h * .020f * s
                    )
                }, deepGold.copy(alpha = .88f), style = Stroke(w * .0055f, cap = StrokeCap.Round))
                drawCircle(rose, w * .007f * s, Offset(anchor.x + dir * w * .038f * s, anchor.y + h * .020f * s))
            }

            // Versailles Celadon & Rococo Rose Cameo Medallions nestled in the scroll curves
            cameoOval(Offset(x(.095f), h * .54f), w * .028f * s, w * .038f * s, celadon)
            drawCircle(pearl, w * .008f * s, Offset(x(.095f), h * .54f))
            cameoOval(Offset(x(.110f), h * .78f), w * .022f * s, w * .028f * s, rose)
        }

        // 3. Bottom Baroque Cartouche Plinth with intertwined ribbon scrolls & bead garland
        val baseY = h * .905f
        repeat(2) { side ->
            val dir = if (side == 0) -1f else 1f
            drawPath(Path().apply {
                moveTo(center.x + dir * w * .05f, baseY)
                cubicTo(
                    center.x + dir * w * .18f * s, baseY - h * .042f * s,
                    center.x + dir * w * .28f * s, baseY + h * .038f * s,
                    center.x + dir * w * .34f * s, baseY - h * .018f * s
                )
            }, deepGold, style = Stroke(w * .0065f, cap = StrokeCap.Round))
            for (k in 1..4) {
                val t = k / 5f
                val px = center.x + dir * w * (.07f + t * .23f) * s
                val py = baseY + h * (.012f + kotlin.math.sin(t * 3.14159f) * .022f)
                drawCircle(if (k % 2 == 0) gold else rose, w * .0055f * s, Offset(px, py))
            }
        }
        // Central bottom burgundy & pearl oval cameo clasp
        cameoOval(Offset(center.x, baseY), w * .046f * s, w * .028f * s, burgundy)
        drawCircle(Color(0xFFE5BD62), w * .014f * s, Offset(center.x, baseY))
        drawCircle(pearl, w * .0065f * s, Offset(center.x, baseY))
    }
}
