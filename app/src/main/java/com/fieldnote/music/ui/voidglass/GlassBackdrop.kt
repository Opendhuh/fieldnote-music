package com.fieldnote.music.ui.voidglass

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Scale
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.data.local.dao.DiaryCalendarDao
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.core.ui.rememberDeskQuiet
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

private val night = Color(0xFF030508)
internal enum class GlassPage { LIBRARY, PLAYER, DATA, SETTINGS, LIST }

@Composable
internal fun GlassBackdrop(
    track: Track?, playing: Boolean, page: GlassPage, history: DiaryCalendarDao, obscured: Boolean,
    customImages: List<String> = emptyList(), keepCurrentCover: Boolean = false
) {
    val pulse = LocalGlassPulse.current
    val context = LocalContext.current.applicationContext
    val covers by remember(history) { history.observeRecentCovers() }.collectAsState(initial = emptyList())
    val keys = remember(track?.coverUrl, covers, customImages, keepCurrentCover) {
        shardImageKeys(track?.coverUrl, covers, customImages, keepCurrentCover)
    }
    val shatterSingle = remember(track?.coverUrl, customImages, keepCurrentCover) {
        isSingleShatter(track?.coverUrl, customImages, keepCurrentCover)
    }
    var images by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(keys, shatterSingle) {
        if (keys.isEmpty()) { images = emptyList(); return@LaunchedEffect }
        val gate = Semaphore(3)
        val decodeSize = if (shatterSingle) 768 else 384
        val pending = keys.map { key ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val data: Any = File(key).takeIf { it.isFile } ?: if (key.startsWith("/")) return@withPermit null else key
                    withTimeoutOrNull(4500L) {
                        val result = context.imageLoader.execute(ImageRequest.Builder(context)
                            .data(data).size(decodeSize).scale(Scale.FIT).allowHardware(false).build())
                        (result.drawable as? BitmapDrawable)?.bitmap
                    }
                }
            }
        }
        // Don't hold the current artwork hostage to a slow history entry.
        val first = pending.first().await()
        if (first != null && images.firstOrNull() !== first) {
            images = (listOf(first) + images).distinct().take(PrismMesh.MAX_COVERS)
        }
        images = pending.awaitAll().filterNotNull()
    }

    var failed by remember { mutableStateOf(false) }
    val quiet = rememberDeskQuiet(FieldnoteColors.ReduceMotion, obscured)
    val enabled = !quiet && !failed && (playing || track == null)
    var slow by remember(enabled) { mutableStateOf(false) }
    val animate = enabled && !slow
    var view by remember { mutableStateOf<GlassTexture?>(null) }
    DisposableEffect(pulse, animate) {
        pulse.active = animate
        onDispose { pulse.active = false; pulse.impulse = Impulse(); pulse.offset = 0f }
    }
    var lastTrack by remember { mutableStateOf(track?.id) }
    LaunchedEffect(track?.id, playing) {
        if (track != null && playing && lastTrack != track.id) {
            lastTrack = track.id
            pulse.triggerPulse()
        }
    }
    val impulse = pulse.impulse
    LaunchedEffect(impulse, animate) {
        if (animate && impulse.start >= 0) {
            while (isActive && withFrameNanos { t ->
                pulse.offset = impulse.kick(t)
                t - impulse.start < 240_000_000L
            }) Unit
        }
        pulse.offset = 0f
    }

    if (failed) {
        StaticGlass(images)
    } else {
        AndroidView(factory = { ctx ->
            GlassTexture(ctx).also {
                view = it
                it.onFailure = { failed = true }
            }
        }, modifier = Modifier.fillMaxSize(), onRelease = { it.dispose(); view = null },
            update = {
                it.onSlow = { slow = true }
                it.update(images, animate, impulse, coast = !playing && track != null && !quiet && !slow,
                    shatter = shatterSingle && images.size == 1)
            }
        )
        view?.let { texture ->
            // Do not rely on the playback flag changing: paused and reduced-motion
            // surfaces also need a fresh, correctly sized frame on every resume.
            LifecycleResumeEffect(texture) {
                texture.restoreWindow()
                onPauseOrDispose { }
            }
            if (animate) GravityTilt(texture)
        }
    }

    val scrim = remember(page) {
        when (page) {
            GlassPage.PLAYER -> null // Player and desk own their local text scrims, including CLEAN.
            GlassPage.LIBRARY -> Brush.verticalGradient(
                0f to night.copy(.66f), .20f to night.copy(.16f), .36f to night.copy(.57f),
                .58f to night.copy(.56f), 1f to night.copy(.79f)
            )
            GlassPage.DATA -> Brush.verticalGradient(
                0f to night.copy(.5f), .26f to night.copy(.84f), .63f to night.copy(.86f), 1f to night.copy(.64f)
            )
            GlassPage.SETTINGS -> Brush.verticalGradient(
                0f to night.copy(.65f), .22f to night.copy(.45f), .37f to night.copy(.76f), 1f to night.copy(.68f)
            )
            GlassPage.LIST -> Brush.verticalGradient(listOf(night.copy(.57f), night.copy(.77f)))
        }
    }
    if (scrim != null) Box(Modifier.fillMaxSize().background(scrim))
}

@Composable
private fun GravityTilt(view: GlassTexture) {
    DisposableEffect(view) {
        val manager = view.context.getSystemService(SensorManager::class.java)
        val gravity = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = object : SensorEventListener {
            var neutralX = Float.NaN
            var neutralY = 0f
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                if (neutralX.isNaN()) { neutralX = x; neutralY = y }
                val dx = ((x - neutralX) * .007f).coerceIn(-.035f, .035f)
                val dy = ((y - neutralY) * .007f).coerceIn(-.035f, .035f)
                when (view.display?.rotation) {
                    Surface.ROTATION_90 -> view.tilt(-dy, dx)
                    Surface.ROTATION_180 -> view.tilt(-dx, -dy)
                    Surface.ROTATION_270 -> view.tilt(dy, -dx)
                    else -> view.tilt(dx, dy)
                }
            }
        }
        if (gravity != null) manager.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener); view.tilt(0f, 0f) }
    }
}

/** GLES allocation/driver failure only. Reuse the cut geometry, with no clocks or sensors. */
@Composable
private fun StaticGlass(images: List<Bitmap>) {
    val mesh = remember { PrismMesh.vertices() }
    val art = remember(images) { images.map { it.asImageBitmap() } }
    Canvas(Modifier.fillMaxSize()) {
        val stride = PrismMesh.STRIDE
        drawRect(night)
        var at = 0
        while (at < mesh.limit()) {
            val cx = mesh[at + 4]
            val cy = mesh[at + 5]
            val slot = mesh[at + 7].toInt()
            val start = at
            do { at += 3 * stride } while (at < mesh.limit() && mesh[at + 4] == cx && mesh[at + 5] == cy)
            for (copy in -1..1) {
                val x = (cx + copy * 2.76f + 1f) * size.width / 2
                val y = (1f - cy) * size.height / 2
                val shape = Path()
                var radius = 0f
                for (i in start until at step 3 * stride) {
                    val dx = mesh[i + stride] * size.width / 2
                    val dy = -mesh[i + stride + 1] * size.height / 2
                    radius = maxOf(radius, kotlin.math.abs(dx), kotlin.math.abs(dy))
                    if (i == start) shape.moveTo(x + dx, y + dy) else shape.lineTo(x + dx, y + dy)
                }
                if (x + radius < 0 || x - radius > size.width) continue
                shape.close()
                val tint = if (x < center.x) Color(0xFF51C7FF) else Color(0xFFFF8342)
                clipPath(shape) {
                    if (art.isNotEmpty()) {
                        val image = art[slot % art.size]
                        val side = minOf(image.width, image.height)
                        val dest = (2 * radius).toInt() + 2
                        drawImage(image, IntOffset((image.width - side) / 2, (image.height - side) / 2),
                            IntSize(side, side), IntOffset((x - radius).toInt(), (y - radius).toInt()),
                            IntSize(dest, dest), alpha = .5f)
                    }
                    drawRect(Brush.radialGradient(listOf(tint.copy(.34f), tint.copy(.05f)), Offset(x, y), radius))
                }
                drawPath(shape, tint.copy(.8f), style = Stroke(1f))
            }
        }
    }
}
