package com.fieldnote.music.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.asciicover.AsciiCoverView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * MK-I GPU 加速动态 ASCII 流场画布（基于 OpenGL ES 2.0 AsciiCoverView）
 * - 未选图时内置酸橙绿/深翠绿渐变底图，保证随时有流动质感
 * - 播放时流场活跃，暂停时自动降速为微风
 */
@Composable
fun AsciiFlowCanvas(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    sourceBitmap: Bitmap? = null,
    cellSize: Dp = 10.dp
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultBitmap = remember { createDefaultFlowBitmap() }

    // 确保传入 AsciiCoverView 的一定是未回收的软件位图（ARGB_8888）
    val safeBitmap = remember(sourceBitmap) {
        when {
            sourceBitmap == null || sourceBitmap.isRecycled -> defaultBitmap
            Build.VERSION.SDK_INT >= 26 && sourceBitmap.config == Bitmap.Config.HARDWARE -> {
                sourceBitmap.copy(Bitmap.Config.ARGB_8888, false) ?: defaultBitmap
            }
            else -> sourceBitmap
        }
    }

    // 根据 cellSize 粗略换算列数（64..256）
    val columns = remember(cellSize) {
        (960f / cellSize.value.coerceAtLeast(4f)).toInt().coerceIn(64, 160)
    }

    var coverView by remember { mutableStateOf<AsciiCoverView?>(null) }

    // 同步 Activity / 页面生命周期，防止切后台空转或黑屏
    DisposableEffect(lifecycleOwner, coverView) {
        val view = coverView
        if (view != null && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            view.onResume()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view?.onResume()
                Lifecycle.Event.ON_PAUSE -> view?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view?.onPause()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            AsciiCoverView(context).apply {
                setColumns(columns)
                setPaper(0.55f)
                setExposure(0.92f)
                setMotion(if (isPlaying) 0.65f else 0.22f)
                setCover(safeBitmap)
                coverView = this
            }
        },
        update = { view ->
            view.setColumns(columns)
            view.setMotion(if (isPlaying) 0.65f else 0.22f)
            view.setCover(safeBitmap)
        }
    )
}

/**
 * 未选自定义图片时的默认流场底图（酸橙绿 -> 深翠绿 -> 暖琥珀微光）
 */
private fun createDefaultFlowBitmap(): Bitmap {
    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 128f, 128f,
            intArrayOf(
                0xFF16301C.toInt(),
                0xFF5FA824.toInt(),
                0xFFC8FF2E.toInt(),
                0xFF224228.toInt()
            ),
            floatArrayOf(0f, 0.38f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, 128f, 128f, paint)
    return bmp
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
                    while (maxDim / sample > 512) sample *= 2
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    })
                }.getOrNull()
            }
        }
    }
    return state
}