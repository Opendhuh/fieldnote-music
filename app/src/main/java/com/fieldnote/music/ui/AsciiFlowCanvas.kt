package com.fieldnote.music.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.builtInImage
import dev.asciicover.AsciiCoverView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Keep one GL surface per visible canvas. The unwarped photo or procedural
 * landscape is uploaded only on image, tint or aspect changes, never per tick.
 */
@Composable
fun AsciiFlowCanvas(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    sourceBitmap: Bitmap? = null,
    cellSize: Dp = 10.dp,
    columnsOverride: Int? = null,
    reduceMotion: Boolean = FieldnoteColors.ReduceMotion,
    flowTint: Color? = null
) {
    val owner = LocalLifecycleOwner.current
    val columns = (columnsOverride ?: (960f / cellSize.value.coerceAtLeast(4f)).toInt()).coerceIn(64, 160)
    val motion = when {
        reduceMotion -> 0f
        isPlaying -> .65f
        else -> .22f
    }
    val photo = remember(sourceBitmap) {
        sourceBitmap?.takeUnless { it.isRecycled }?.let {
            if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
        }
    }
    var surface by remember { mutableStateOf<AsciiCoverView?>(null) }
    DisposableEffect(owner, surface) {
        val view = surface
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            view?.onPause()
        }
    }
    BoxWithConstraints(modifier) {
        // Preserve the horizon's vertical position in both a tall phone and a wide player.
        val ratio = ((maxWidth.value / maxHeight.value.coerceAtLeast(1f)).coerceIn(.25f, 4f) * 40).roundToInt()
        val landscape = if (photo == null) {
            val generation by produceState<Bitmap?>(null, ratio, flowTint) {
                value = withContext(Dispatchers.Default) {
                    grassWave(ratio / 40f, flowTint?.toArgb())
                }
            }
            generation
        } else null
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context -> AsciiCoverView(context).also { surface = it } },
            update = { view ->
                view.setColumns(columns)
                view.setPaper(if (photo == null) .095f else .24f)
                view.setExposure(1f)
                view.setMotion(motion)
                view.setCover(photo ?: landscape)
            }
        )
    }
}

/** One shared path format for the library deck, desk mode and the settings preview. */
@Composable
fun rememberAsciiBitmap(path: String?): Bitmap? = key(path) {
    val resources = LocalContext.current.resources
    val bitmap by produceState<Bitmap?>(null) {
        if (path.isNullOrBlank()) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val image = builtInImage(path)
                fun decode(opts: BitmapFactory.Options): Bitmap? {
                    opts.inScaled = false
                    return if (image != null) BitmapFactory.decodeResource(resources, image, opts)
                    else BitmapFactory.decodeFile(path, opts)
                }
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                decode(options)
                if (options.outWidth <= 0 || options.outHeight <= 0) return@runCatching null
                val longest = maxOf(options.outWidth, options.outHeight)
                var sample = 1
                while (longest / sample > 768) sample *= 2
                decode(BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            }.getOrNull()
        }
    }
    bitmap
}
