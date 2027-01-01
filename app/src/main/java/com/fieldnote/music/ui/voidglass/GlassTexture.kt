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
import com.fieldnote.music.core.log.FieldnoteLogger

/** A TextureView keeps the GPU passes behind Compose, even in Android's dialog/edge-to-edge windows.
 * EGL and all GL resources belong to a dedicated thread; no per-frame state reaches composition. */
internal class GlassTexture(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private var worker: RenderLoop? = null
    private var covers: List<Bitmap> = emptyList()
    private var animate = false
    private var easePause = false
    private var shatterSingle = false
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

    fun update(images: List<Bitmap>, moving: Boolean, pulse: Impulse, coast: Boolean, shatter: Boolean = false) {
        if (covers === images && moving == animate && pulse == impulse && coast == easePause && shatter == shatterSingle) return
        covers = images
        animate = moving
        easePause = coast
        shatterSingle = shatter
        impulse = pulse
        worker?.update(images, moving, pulse, coast, shatter)
    }

    // Focus changes can occur without a lifecycle or layout change, e.g. in split screen.
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) restoreWindow()
    }

    fun restoreWindow() {
        if (!disposed && width > 0 && height > 0) worker?.resize(width, height)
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
        renderer.update(covers, animate, impulse, easePause, shatterSingle)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        worker?.resize(width, height)
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        val previous = worker ?: return true
        worker = null
        previous.stop(releaseTexture = true)
        clock = GlassClock(clock.elapsedMs)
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
    private var shatterSingle = false
    private var upload = true
    private var queued = false
    private var running = false
    private var failed = false
    @Volatile private var closing = false
    private var impulse = Impulse()
    private val viewport = GlassViewport()
    private val measured = IntArray(2)
    private var retryPending = false
    private val retry = Runnable {
        retryPending = false
        schedule()
    }
    private var mismatchReported = false
    private var lastWarning = -1L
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
        renderer = PrismRenderer(app).also { scene ->
            scene.dustError?.let { FieldnoteLogger.w("GLASS", "星尘着色器不可用，保留玻璃 · $it") }
        }
        upload = true
    }

    fun resize(newWidth: Int, newHeight: Int) {
        handler.post {
            viewport.window(newWidth, newHeight)
            cancelRetry()
            schedule()
        }
    }

    fun update(covers: List<Bitmap>, animated: Boolean, pulse: Impulse, easePause: Boolean, shatter: Boolean) {
        handler.post {
            if (images !== covers || shatterSingle != shatter) {
                images = covers
                shatterSingle = shatter
                upload = true
            }
            if (running != animated || (clock.coasting && !easePause)) {
                clock.resetTiming(easePause && running && !animated && !clock.frozen)
            }
            running = animated
            impulse = if (running) pulse else Impulse()
            schedule()
        }
    }

    private fun cancelRetry() {
        if (!retryPending) return
        handler.removeCallbacks(retry)
        retryPending = false
    }

    private fun schedule() {
        if (queued || closing || failed || !viewport.drawable) return
        queued = true
        choreographer.postFrameCallback(this)
    }

    /** eglQuerySurface reads the drawable size, without a GPU readback or a UI round trip. */
    private fun measureOutput(): Boolean =
        E.eglQuerySurface(display, surface, E.EGL_WIDTH, measured, 0) &&
            E.eglQuerySurface(display, surface, E.EGL_HEIGHT, measured, 1) &&
            measured[0] > 0 && measured[1] > 0

    private fun reportChange(now: Long) {
        if (viewport.mismatch == mismatchReported) return
        mismatchReported = viewport.mismatch
        if (mismatchReported && (lastWarning < 0 || now - lastWarning > 5_000_000_000L)) {
            lastWarning = now
            FieldnoteLogger.w("GLASS", "输出尺寸不同，已按窗口铺满 · ${viewport.describe()}")
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        queued = false
        if (closing || failed || !viewport.drawable) return
        try {
            val particles = clock.particles
            val quality = clock.quality
            if (running || clock.coasting) clock.frame(frameTimeNanos)
            if (particles != clock.particles || quality != clock.quality || (running && clock.frozen)) {
                FieldnoteLogger.i("GLASS", "持续慢帧 · 粒子=${clock.particles} 画质=${clock.quality} 静止=${clock.frozen}")
            }
            if (viewport.prepare(clock.quality)) {
                texture.setDefaultBufferSize(viewport.sceneWidth, viewport.sceneHeight)
            }
            if (renderer == null) open()
            val scene = checkNotNull(renderer)
            if (upload) {
                scene.setCovers(images, shatterSingle)
                upload = false
            }
            // A zero-size or transiently invalid window is common during a task switch.
            // Never draw to it or busy-loop. The next resume/resize can also restart us.
            if (!measureOutput() || !viewport.output(measured[0], measured[1])) {
                if (!closing && !retryPending) {
                    when (val delay = viewport.retryDelayMs()) {
                        null -> FieldnoteLogger.w("GLASS", "等待窗口恢复 · ${viewport.describe()}")
                        0L -> schedule()
                        else -> retryPending = handler.postDelayed(retry, delay)
                    }
                }
                return
            }
            cancelRetry()
            reportChange(frameTimeNanos)
            if (running) {
                x += .085f * (targetX - x)
                y += .085f * (targetY - y)
            }
            scene.draw(viewport.sceneWidth, viewport.sceneHeight, density * viewport.scale, clock.elapsedMs,
                impulse.kick(frameTimeNanos), impulse.flash(frameTimeNanos), x, y,
                viewport.outputWidth, viewport.outputHeight, clock.particles, shatterSingle)
            check(E.eglSwapBuffers(display, surface)) { "eglSwapBuffers 0x${E.eglGetError().toString(16)}" }
            if (running && clock.frozen) {
                running = false
                slow()
            }
            if (running || clock.coasting) {
                schedule()
            } else {
                val valid = measureOutput()
                if (viewport.needsRedraw(if (valid) measured[0] else 0, if (valid) measured[1] else 0)) schedule()
            }
        } catch (e: Exception) {
            failed = true
            if (!closing) {
                FieldnoteLogger.e("GLASS", "已切换为静态背景 · ${viewport.describe()}", e)
                Log.w("VoidShards", "Static fallback after render failure", e)
                fail()
            }
        }
    }

    fun stop(releaseTexture: Boolean) {
        closing = true
        handler.post {
            cancelRetry()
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
