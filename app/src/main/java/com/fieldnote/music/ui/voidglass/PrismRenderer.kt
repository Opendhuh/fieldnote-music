package com.fieldnote.music.ui.voidglass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.opengl.GLES30 as GL
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Owns a single GLES 3 context's resources. Construct, update, draw and release on its
 * render thread. Only artwork enters the scene texture; UI is composited independently.
 */
internal class PrismRenderer(context: Context) {
    private val textures = IntArray(2)
    private val framebuffer = IntArray(1)
    private val vertexArray = IntArray(1)
    private val vertexBuffer = IntArray(1)
    private val status = IntArray(1)
    private var base = 0
    private var shards = 0
    private var prism = 0
    private var dust = 0
    private var dustClock = -1
    private var dustField = -1
    private var dustTilt = -1
    var dustError: String? = null
        private set
    private var baseClock = -1
    private var shardClock = -1
    private var prismClock = -1
    private var tiltLocation = -1
    private var flashLocation = -1
    private var densityLocation = -1
    private var countLocation = -1
    private var shatterLocation = -1
    private var vertexCount = 0
    private var widthPx = 0
    private var heightPx = 0
    private var layerCount = 0
    private var texSize = 0

    private companion object {
        const val SIZE = 384
        const val SINGLE_SIZE = 768
        const val ARRAY = GL.GL_TEXTURE_2D_ARRAY
        const val HEADER = "#version 300 es\nprecision highp float;\n"
    }

    init {
        try {
            fun source(name: String) = context.assets.open("voidglass/$name").bufferedReader().use { it.readText() }
            val vertex = HEADER + source("relay.glsl")
            val fragment = HEADER + source("optics.glsl")
            val quad = vertex + source("quad.vert")
            base = link(quad, fragment + source("base.frag"))
            shards = link(vertex + source("shard.vert"), fragment + source("shard.frag"))
            prism = link(quad, fragment + source("prism.frag"))
            baseClock = uniform(base, "uClock")
            shardClock = uniform(shards, "uClock")
            prismClock = uniform(prism, "uClock")
            tiltLocation = uniform(shards, "uTilt")
            densityLocation = uniform(shards, "uDpr")
            countLocation = uniform(shards, "uLayerCount")
            shatterLocation = uniform(shards, "uShatterSingle")
            flashLocation = uniform(prism, "uFlash")
            GL.glUseProgram(shards)
            GL.glUniform1i(uniform(shards, "uImages"), 0)
            GL.glUseProgram(prism)
            GL.glUniform1i(uniform(prism, "uScene"), 1)

            // A vendor compiler rejecting the optional particle shader must not
            // disable the existing glass. Keep the two core passes usable.
            try {
                dust = link(vertex + source("stardust.vert"), fragment + source("stardust.frag"))
                dustClock = uniform(dust, "uClock")
                dustField = uniform(dust, "uField")
                dustTilt = uniform(dust, "uTilt")
            } catch (error: Exception) {
                if (dust != 0) GL.glDeleteProgram(dust)
                dust = 0
                dustError = error.message?.take(180) ?: error.javaClass.simpleName
            }

            initGeometry()
            GL.glGenTextures(2, textures, 0)
            GL.glGenFramebuffers(1, framebuffer, 0)
            check(textures.all { it != 0 } && framebuffer[0] != 0)
            GL.glActiveTexture(GL.GL_TEXTURE0)
            configureTexture(ARRAY, textures[0], GL.GL_LINEAR_MIPMAP_LINEAR)
            GL.glActiveTexture(GL.GL_TEXTURE1)
            configureTexture(GL.GL_TEXTURE_2D, textures[1], GL.GL_LINEAR)
            GL.glDisable(GL.GL_DITHER)
            GL.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA)
            checkGl("initialization")
        } catch (error: Throwable) {
            release()
            throw error
        }
    }

    private fun checkGl(operation: String) {
        val error = GL.glGetError()
        check(error == GL.GL_NO_ERROR) { "Void Shards $operation failed: GL 0x${error.toString(16)}" }
    }

    private fun uniform(program: Int, name: String) =
        GL.glGetUniformLocation(program, name).also { check(it >= 0) { "Missing uniform $name" } }

    private fun link(vertex: String, fragment: String): Int {
        val program = GL.glCreateProgram()
        check(program != 0)
        fun attach(kind: Int, source: String) {
            val shader = GL.glCreateShader(kind)
            check(shader != 0)
            try {
                GL.glShaderSource(shader, source)
                GL.glCompileShader(shader)
                GL.glGetShaderiv(shader, GL.GL_COMPILE_STATUS, status, 0)
                check(status[0] != 0) { GL.glGetShaderInfoLog(shader) }
                GL.glAttachShader(program, shader)
            } finally {
                GL.glDeleteShader(shader)
            }
        }
        return try {
            attach(GL.GL_VERTEX_SHADER, vertex)
            attach(GL.GL_FRAGMENT_SHADER, fragment)
            GL.glLinkProgram(program)
            GL.glGetProgramiv(program, GL.GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { GL.glGetProgramInfoLog(program) }
            program
        } catch (error: Throwable) {
            GL.glDeleteProgram(program)
            throw error
        }
    }

    private fun initGeometry() {
        val data = PrismMesh.vertices()
        vertexCount = data.remaining() / PrismMesh.STRIDE
        GL.glGenVertexArrays(1, vertexArray, 0)
        GL.glGenBuffers(1, vertexBuffer, 0)
        check(vertexArray[0] != 0 && vertexBuffer[0] != 0)
        GL.glBindVertexArray(vertexArray[0])
        GL.glBindBuffer(GL.GL_ARRAY_BUFFER, vertexBuffer[0])
        GL.glBufferData(GL.GL_ARRAY_BUFFER, data.remaining() * Float.SIZE_BYTES, data, GL.GL_STATIC_DRAW)
        for (slot in 0..4) {
            GL.glEnableVertexAttribArray(slot)
            GL.glVertexAttribPointer(
                slot, if (slot == 4) 2 else 4, GL.GL_FLOAT, false,
                PrismMesh.STRIDE * Float.SIZE_BYTES, slot * 4 * Float.SIZE_BYTES,
            )
        }
        GL.glBindVertexArray(0)
        GL.glBindBuffer(GL.GL_ARRAY_BUFFER, 0)
    }

    private fun configureTexture(target: Int, id: Int, minFilter: Int) {
        GL.glBindTexture(target, id)
        GL.glTexParameteri(target, GL.GL_TEXTURE_MIN_FILTER, minFilter)
        GL.glTexParameteri(target, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR)
        GL.glTexParameteri(target, GL.GL_TEXTURE_WRAP_S, GL.GL_CLAMP_TO_EDGE)
        GL.glTexParameteri(target, GL.GL_TEXTURE_WRAP_T, GL.GL_CLAMP_TO_EDGE)
    }

    private var staging: Bitmap? = null
    private var pixels: ByteBuffer? = null

    /** The first bitmap is the current cover. No caller-owned bitmap is kept or recycled. */
    fun setCovers(bitmaps: List<Bitmap>, shatterSingle: Boolean = false) {
        check(shards != 0)
        val count = bitmaps.size.coerceIn(1, PrismMesh.MAX_COVERS)
        val size = if (shatterSingle && count == 1 && bitmaps.isNotEmpty()) SINGLE_SIZE else SIZE
        GL.glActiveTexture(GL.GL_TEXTURE0)
        GL.glBindTexture(ARRAY, textures[0])
        if (count != layerCount || size != texSize) {
            GL.glTexImage3D(
                ARRAY, 0, GL.GL_RGBA8, size, size, count, 0,
                GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, null,
            )
            checkGl("cover allocation")
            texSize = size
        }

        // Reuse one square and one native upload buffer per resolution, including across song changes.
        val square = staging?.takeIf { it.width == size && it.height == size } ?: run {
            staging?.recycle()
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { staging = it }
        }
        val neededBytes = size * size * 4
        val upload = pixels?.takeIf { it.capacity() == neededBytes } ?: ByteBuffer.allocateDirect(neededBytes)
            .order(ByteOrder.nativeOrder()).also { pixels = it }
        val canvas = Canvas(square)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val dst = Rect(0, 0, size, size)
        val crop = Rect()
        for (i in 0 until count) {
            val cover = bitmaps.getOrNull(i)?.takeUnless { it.isRecycled }
            if (cover == null) {
                paint.shader = LinearGradient(
                    0f, 0f, size.toFloat(), size * .83f,
                    intArrayOf(0xff455b76.toInt(), 0xff141d2b.toInt(), 0xff86604e.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
                canvas.drawRect(dst, paint)
                paint.shader = null
            } else {
                val image = if (cover.config == Bitmap.Config.HARDWARE) {
                    checkNotNull(cover.copy(Bitmap.Config.ARGB_8888, false))
                } else cover
                try {
                    val side = minOf(image.width, image.height)
                    val x = (image.width - side) / 2
                    val y = (image.height - side) / 2
                    crop.set(x, y, x + side, y + side)
                    canvas.drawColor(0xff030508.toInt())
                    canvas.drawBitmap(image, crop, dst, paint)
                } finally {
                    if (image !== cover) image.recycle()
                }
            }
            upload.clear()
            square.copyPixelsToBuffer(upload)
            upload.flip()
            GL.glTexSubImage3D(
                ARRAY, 0, 0, 0, i, size, size, 1,
                GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, upload,
            )
        }
        GL.glGenerateMipmap(ARRAY)
        checkGl("cover upload")
        layerCount = count
    }

    private fun ensureTarget(width: Int, height: Int) {
        if (width == widthPx && height == heightPx) return
        GL.glActiveTexture(GL.GL_TEXTURE1)
        GL.glBindTexture(GL.GL_TEXTURE_2D, textures[1])
        GL.glTexImage2D(
            GL.GL_TEXTURE_2D, 0, GL.GL_RGBA8, width, height, 0,
            GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, null,
        )
        checkGl("scene allocation")
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, framebuffer[0])
        try {
            GL.glFramebufferTexture2D(
                GL.GL_FRAMEBUFFER, GL.GL_COLOR_ATTACHMENT0, GL.GL_TEXTURE_2D, textures[1], 0,
            )
            val result = GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER)
            check(result == GL.GL_FRAMEBUFFER_COMPLETE) { "Incomplete prism FBO 0x${result.toString(16)}" }
        } finally {
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, 0)
        }
        widthPx = width
        heightPx = height
    }

    fun draw(
        width: Int, height: Int, density: Float, elapsedMs: Double,
        kick: Float, flash: Float, tiltX: Float, tiltY: Float,
        outputWidth: Int, outputHeight: Int, particleCount: Int,
        shatterSingle: Boolean = false,
    ) {
        if (width <= 0 || height <= 0 || outputWidth <= 0 || outputHeight <= 0) return
        check(shards != 0)
        if (layerCount == 0) setCovers(emptyList())
        ensureTarget(width, height)
        val phase = PrismMesh.phase(elapsedMs)
        val brightness = flash.coerceIn(0f, 1f)

        // Pass 1: clear every pixel with the base field, then composite all 27 facets
        // in one instanced draw. The two neighbouring copies make wrapping continuous.
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, framebuffer[0])
        GL.glViewport(0, 0, width, height)
        GL.glDisable(GL.GL_BLEND)
        GL.glUseProgram(base)
        GL.glUniform4f(baseClock, phase, 0f, 0f, 0f)
        GL.glDrawArrays(GL.GL_TRIANGLES, 0, 3)
        GL.glEnable(GL.GL_BLEND)
        if (dust != 0 && particleCount > 0) {
            GL.glUseProgram(dust)
            GL.glBlendFunc(GL.GL_ONE, GL.GL_ONE)
            GL.glUniform4f(dustClock, phase, width.toFloat() / height, kick.coerceIn(-1f, 1f), brightness)
            GL.glUniform3f(dustField, width.toFloat(), height.toFloat(), density.coerceAtLeast(.25f))
            GL.glUniform2f(dustTilt, tiltX, tiltY)
            GL.glDrawArraysInstanced(GL.GL_TRIANGLE_STRIP, 0, 4, particleCount)
            GL.glBlendFunc(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA)
        }
        GL.glUseProgram(shards)
        GL.glBindVertexArray(vertexArray[0])
        GL.glActiveTexture(GL.GL_TEXTURE0)
        GL.glBindTexture(ARRAY, textures[0])
        GL.glUniform4f(shardClock, phase, width.toFloat() / height, kick.coerceIn(-1f, 1f), brightness)
        GL.glUniform1f(densityLocation, density.coerceAtLeast(.25f))
        GL.glUniform1f(countLocation, layerCount.toFloat())
        GL.glUniform1f(shatterLocation, if (shatterSingle && layerCount == 1) 1f else 0f)
        GL.glUniform2f(tiltLocation, tiltX, tiltY)
        GL.glDrawArraysInstanced(GL.GL_TRIANGLES, 0, vertexCount, 3)
        GL.glBindVertexArray(0)

        // Pass 2: bend the whole scene, including silhouettes, before Android draws any text.
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, 0)
        // A viewport survives framebuffer changes. After task switching Android can
        // replace the window buffer with a full-size one even if the FBO is unchanged.
        GL.glViewport(0, 0, outputWidth, outputHeight)
        GL.glDisable(GL.GL_BLEND)
        GL.glUseProgram(prism)
        GL.glActiveTexture(GL.GL_TEXTURE1)
        GL.glBindTexture(GL.GL_TEXTURE_2D, textures[1])
        GL.glUniform4f(prismClock, phase, 0f, 0f, 0f)
        GL.glUniform1f(flashLocation, brightness)
        GL.glDrawArrays(GL.GL_TRIANGLES, 0, 3)
    }

    fun release() {
        GL.glUseProgram(0)
        GL.glDeleteTextures(2, textures, 0)
        GL.glDeleteFramebuffers(1, framebuffer, 0)
        GL.glDeleteVertexArrays(1, vertexArray, 0)
        GL.glDeleteBuffers(1, vertexBuffer, 0)
        if (dust != 0) GL.glDeleteProgram(dust)
        dust = 0
        if (base != 0) GL.glDeleteProgram(base)
        if (shards != 0) GL.glDeleteProgram(shards)
        if (prism != 0) GL.glDeleteProgram(prism)
        base = 0
        shards = 0
        prism = 0
        textures.fill(0)
        framebuffer.fill(0)
        vertexArray.fill(0)
        vertexBuffer.fill(0)
        staging?.recycle()
        staging = null
        pixels = null
    }
}
