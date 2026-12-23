package com.fieldnote.music.ui.voidglass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14 as E
import android.opengl.EGLConfig
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Choreographer
import android.view.TextureView
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A TextureView keeps the GPU passes behind Compose, even in Android's dialog/edge-to-edge windows.
 * EGL and all GL resources belong to a dedicated thread; no per-frame state reaches composition. */
internal class GlassTexture(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var worker: RenderLoop? = null
    private var covers: List<Bitmap> = emptyList()
    private var animate = false
    private var impulse = Impulse()
    private var disposed = false
    private var clock = GlassClock()
    var onFailure: () -> Unit = {}
    var onSlow: () -> Unit = {}

    init {
        isOpaque = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        surfaceTextureListener = this
    }

    fun update(images: List<Bitmap>, moving: Boolean, pulse: Impulse) {
        if (covers === images && moving == animate && pulse == impulse) return
        covers = images
        animate = moving
        impulse = pulse
        worker?.update(images, moving, pulse)
    }

    fun tilt(x: Float, y: Float) {
        worker?.run { targetX = x; targetY = y }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        if (disposed) return
        val renderer = RenderLoop(context.applicationContext, texture, resources.displayMetrics.density, clock)
        worker = renderer
        renderer.fail = { post { if (worker === renderer) onFailure() } }
        renderer.slow = { post { if (worker === renderer) onSlow() } }
        renderer.resize(width, height)
        renderer.update(covers, animate, impulse)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        worker?.resize(width, height)
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        val previous = worker ?: return true
        worker = null
        previous.stop(releaseTexture = true)
        clock = GlassClock()
        // The worker releases the texture after the last possible swap, never while it is in use.
        return false
    }

    fun dispose() {
        disposed = true
        worker?.stop(releaseTexture = false)
        worker = null
        covers = emptyList()
    }
}

private class RenderLoop(
    private val app: Context,
    private val texture: SurfaceTexture,
    private val density: Float,
    private val clock: GlassClock
) : Choreographer.FrameCallback {
    private val thread = HandlerThread("Fieldnote-Prism").apply { start() }
    private val handler = Handler(thread.looper)
    private val choreographer by lazy { Choreographer.getInstance() }
    private var display = E.EGL_NO_DISPLAY
    private var surface = E.EGL_NO_SURFACE
    private var context = E.EGL_NO_CONTEXT
    private var renderer: PrismRenderer? = null
    private var images: List<Bitmap> = emptyList()
    private var upload = true
    private var queued = false
    private var running = false
    private var failed = false
    @Volatile private var closing = false
    private var impulse = Impulse()
    private var width = 0
    private var height = 0
    private var w = 0
    private var h = 0
    private var scale = 1f
    @Volatile var targetX = 0f
    @Volatile var targetY = 0f
    private var x = 0f
    private var y = 0f
    var fail: () -> Unit = {}
    var slow: () -> Unit = {}

    private fun open() {
        display = E.eglGetDisplay(E.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(display != E.EGL_NO_DISPLAY && E.eglInitialize(display, version, 0, version, 1))
        val config = arrayOfNulls<EGLConfig>(1)
        val attrs = intArrayOf(
            E.EGL_RENDERABLE_TYPE, 0x40, // EGL_OPENGL_ES3_BIT_KHR
            E.EGL_SURFACE_TYPE, E.EGL_WINDOW_BIT, E.EGL_RED_SIZE, 8,
            E.EGL_GREEN_SIZE, 8, E.EGL_BLUE_SIZE, 8, E.EGL_NONE
        )
        check(E.eglChooseConfig(display, attrs, 0, config, 0, 1, IntArray(1), 0))
        val format = checkNotNull(config[0])
        context = E.eglCreateContext(display, format, E.EGL_NO_CONTEXT,
            intArrayOf(E.EGL_CONTEXT_CLIENT_VERSION, 3, E.EGL_NONE), 0)
        check(context != E.EGL_NO_CONTEXT)
        surface = E.eglCreateWindowSurface(display, format, texture, intArrayOf(E.EGL_NONE), 0)
        check(surface != E.EGL_NO_SURFACE && E.eglMakeCurrent(display, surface, surface, context))
        renderer = PrismRenderer(app)
        upload = true
    }

    fun resize(newWidth: Int, newHeight: Int) {
        handler.post {
            width = newWidth
            height = newHeight
            schedule()
        }
    }

    fun update(covers: List<Bitmap>, animated: Boolean, pulse: Impulse) {
        handler.post {
            if (images !== covers) {
                images = covers
                upload = true
            }
            if (running != animated) clock.resetTiming()
            running = animated
            impulse = if (running) pulse else Impulse()
            schedule()
        }
    }

    private fun schedule() {
        if (queued || closing || failed || width <= 0 || height <= 0) return
        queued = true
        choreographer.postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        queued = false
        if (closing || failed || width <= 0 || height <= 0) return
        try {
            if (running) clock.frame(frameTimeNanos)
            // Bound fragment work and memory on very high-DPI displays. HUD stays native-resolution.
            val factor = minOf(1f, sqrt(1_440_000f / (width.toFloat() * height))) * clock.quality
            val nextW = (width * factor).roundToInt().coerceAtLeast(1)
            val nextH = (height * factor).roundToInt().coerceAtLeast(1)
            if (w != nextW || h != nextH) {
                w = nextW; h = nextH; scale = factor
                texture.setDefaultBufferSize(w, h)
            }
            if (renderer == null) open()
            val scene = checkNotNull(renderer)
            if (upload) {
                scene.setCovers(images)
                upload = false
            }
            if (running) {
                x += .085f * (targetX - x)
                y += .085f * (targetY - y)
            }
            scene.draw(w, h, density * scale, clock.elapsedMs,
                impulse.kick(frameTimeNanos), impulse.flash(frameTimeNanos), x, y)
            check(E.eglSwapBuffers(display, surface))
            if (clock.frozen) slow() else if (running) schedule()
        } catch (e: Exception) {
            failed = true
            if (!closing) {
                Log.w("VoidShards", "Static fallback after render failure", e)
                fail()
            }
        }
    }

    fun stop(releaseTexture: Boolean) {
        closing = true
        handler.post {
            if (queued) choreographer.removeFrameCallback(this)
            if (display != E.EGL_NO_DISPLAY) {
                renderer?.release()
                E.eglMakeCurrent(display, E.EGL_NO_SURFACE, E.EGL_NO_SURFACE, E.EGL_NO_CONTEXT)
                if (surface != E.EGL_NO_SURFACE) E.eglDestroySurface(display, surface)
                if (context != E.EGL_NO_CONTEXT) E.eglDestroyContext(display, context)
                E.eglTerminate(display)
                E.eglReleaseThread()
            }
            if (releaseTexture) texture.release()
            thread.quitSafely()
        }
    }
}
