package dev.asciicover;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import static android.opengl.GLES20.*;

final class CoverRenderer implements GLSurfaceView.Renderer {
    // Latest state from the UI thread. All GL objects and cached fields below
    // are touched only by the GL thread.
    volatile Bitmap cover;
    volatile int columns = 200;
    volatile float motion = 0.65f, paper = 0.66f, exposure = 0.90f, bass = 0f;

    private final AssetManager assets;
    private final FloatBuffer quad = ByteBuffer.allocateDirect(8 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private int width, height, gridW, gridH, textureLimit;
    private int coverTex, fieldTex, atlasTex, framebuffer;
    private int fieldProgram, paintProgram, fieldGrid, paintGrid, phaseLoc,
            motionLoc, screenLoc, paperLoc, exposureLoc;
    private boolean geometryDirty = true;
    private Bitmap preparedFor;
    private long previousNanos;
    private double seconds;
    private float smoothedBass;

    CoverRenderer(AssetManager assets) {
        this.assets = assets;
        quad.put(new float[]{-1, -1, 1, -1, -1, 1, 1, 1}).position(0);
    }

    @Override public void onSurfaceCreated(GL10 unused, EGLConfig config) {
        glDisable(GL_DITHER); // The field's alpha is data.
        glDisable(GL_BLEND);
        glClearColor(0, 0, 0, 1);
        int[] id = new int[1];
        glGetIntegerv(GL_MAX_TEXTURE_SIZE, id, 0);
        textureLimit = id[0];
        String vertex = text("fullscreen.vert");
        fieldProgram = program(vertex, text("field.frag"));
        paintProgram = program(vertex, text("paint.frag"));
        glUseProgram(fieldProgram);
        bindSampler(fieldProgram, "uCover", 0);
        fieldGrid = location(fieldProgram, "uGrid");
        phaseLoc = location(fieldProgram, "uPhase");
        motionLoc = location(fieldProgram, "uMotion");
        glUseProgram(paintProgram);
        bindSampler(paintProgram, "uField", 0);
        bindSampler(paintProgram, "uAtlas", 1);
        paintGrid = location(paintProgram, "uGrid");
        screenLoc = location(paintProgram, "uScreen");
        paperLoc = location(paintProgram, "uPaper");
        exposureLoc = location(paintProgram, "uExposure");
        glActiveTexture(GL_TEXTURE0);
        coverTex = texture(GL_LINEAR);
        fieldTex = texture(GL_NEAREST);
        atlasTex = texture(GL_LINEAR);
        try (InputStream in = assets.open("ascii_cover/glyphs.png")) {
            Bitmap atlas = BitmapFactory.decodeStream(in);
            if (atlas == null) throw new IllegalStateException("Cannot decode glyphs.png");
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, atlas, 0);
            atlas.recycle();
        } catch (IOException e) {
            throw new IllegalStateException("Missing glyph atlas", e);
        }
        glGenFramebuffers(1, id, 0);
        framebuffer = id[0];
        preparedFor = null;
        geometryDirty = true;
        gridW = gridH = 0;
        previousNanos = 0;
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, quad);
        glEnableVertexAttribArray(0);
    }

    @Override public void onSurfaceChanged(GL10 unused, int w, int h) {
        width = w;
        height = h;
        geometryDirty = true;
    }

    @Override public void onDrawFrame(GL10 unused) {
        if (width < 1 || height < 1) return;
        Bitmap current = cover;
        if (current == null) {
            preparedFor = null;
            previousNanos = 0;
            smoothedBass = 0;
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glClear(GL_COLOR_BUFFER_BIT);
            return;
        }
        // Use >=4 physical pixels per cell; preserve a roughly 5:7 cell aspect.
        float cell = Math.max(4f, Math.min(width, height) / (float) columns);
        cell = Math.max(cell, Math.max(width, height / 1.4f) / textureLimit);
        int cols = Math.max(1, (int) Math.ceil(width / cell));
        int rows = Math.max(1, (int) Math.ceil(height / (cell * 1.4f)));
        if (cols != gridW || rows != gridH) {
            gridW = cols;
            gridH = rows;
            allocateField();
            geometryDirty = true;
        }
        if (geometryDirty || current != preparedFor) {
            Bitmap reduced = prefilter(current);
            bindTexture(0, coverTex);
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, reduced, 0);
            reduced.recycle();
            preparedFor = current;
            geometryDirty = false;
        }

        long now = System.nanoTime();
        double dt = previousNanos == 0 ? 0 : Math.min((now - previousNanos)*1e-9, 0.1);
        previousNanos = now;
        float baseMotion = motion;
        if (baseMotion > 0f) seconds = (seconds + dt) % 24.0;
        float target = bass;
        double tau = target > smoothedBass ? 0.09 : 0.36;
        smoothedBass += (target - smoothedBass) * (float) (1.0 - Math.exp(-dt/tau));

        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glViewport(0, 0, gridW, gridH);
        glUseProgram(fieldProgram);
        glUniform2f(fieldGrid, gridW, gridH);
        glUniform1f(phaseLoc, (float) (seconds * Math.PI * 2 / 24.0));
        glUniform1f(motionLoc, Math.min(1f, baseMotion * (1f + 0.6f*smoothedBass)));
        bindTexture(0, coverTex);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width, height);
        glUseProgram(paintProgram);
        glUniform2f(paintGrid, gridW, gridH);
        glUniform2f(screenLoc, width, height);
        glUniform1f(paperLoc, paper);
        glUniform1f(exposureLoc, exposure);
        bindTexture(0, fieldTex);
        bindTexture(1, atlasTex);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }

    private void allocateField() {
        bindTexture(0, fieldTex);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, gridW, gridH, 0,
                GL_RGBA, GL_UNSIGNED_BYTE, null);
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, fieldTex, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("ASCII field framebuffer incomplete");
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    // Center-crop using screen aspect before resampling into non-square glyph cells.
    // Halve progressively to suppress high-frequency aliasing. Only runs for a new
    // cover, surface size or grid size. The caller's bitmap is never recycled here.
    private Bitmap prefilter(Bitmap source) {
        int sw = source.getWidth(), sh = source.getHeight();
        double fit = Math.min(sw / (double) width, sh / (double) height);
        int cw = Math.max(1, Math.min(sw, (int) Math.round(width*fit)));
        int ch = Math.max(1, Math.min(sh, (int) Math.round(height*fit)));
        int left = (sw-cw)/2, top = (sh-ch)/2;
        Rect src = new Rect(left, top, left+cw, top+ch);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        Bitmap input = source;
        do {
            int nextW = Math.max(gridW, (src.width()+1)/2);
            int nextH = Math.max(gridH, (src.height()+1)/2);
            Bitmap result = Bitmap.createBitmap(nextW, nextH, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            canvas.drawColor(Color.BLACK);
            canvas.drawBitmap(input, src, new Rect(0, 0, nextW, nextH), paint);
            if (input != source) input.recycle();
            input = result;
            src.set(0, 0, nextW, nextH);
        } while (input.getWidth() != gridW || input.getHeight() != gridH);
        return input;
    }

    private String text(String name) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(assets.open("ascii_cover/" + name), "UTF-8"))) {
            StringBuilder out = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) out.append(line).append('\n');
            return out.toString();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot open " + name, e);
        }
    }

    private static int shader(int type, String text) {
        int id = glCreateShader(type);
        glShaderSource(id, text);
        glCompileShader(id);
        int[] ok = new int[1];
        glGetShaderiv(id, GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new IllegalStateException(glGetShaderInfoLog(id));
        return id;
    }

    private static int program(String vert, String frag) {
        int p = glCreateProgram();
        int v = shader(GL_VERTEX_SHADER, vert), f = shader(GL_FRAGMENT_SHADER, frag);
        glAttachShader(p, v);
        glAttachShader(p, f);
        glBindAttribLocation(p, 0, "aPosition");
        glLinkProgram(p);
        int[] ok = new int[1];
        glGetProgramiv(p, GL_LINK_STATUS, ok, 0);
        glDeleteShader(v);
        glDeleteShader(f);
        if (ok[0] == 0) throw new IllegalStateException(glGetProgramInfoLog(p));
        return p;
    }

    private static int location(int p, String name) {
        int loc = glGetUniformLocation(p, name);
        if (loc < 0) throw new IllegalStateException("Missing uniform " + name);
        return loc;
    }

    private static void bindSampler(int p, String name, int unit) {
        glUniform1i(location(p, name), unit);
    }

    private static void bindTexture(int unit, int id) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, id);
    }

    private static int texture(int filter) {
        int[] id = new int[1];
        glGenTextures(1, id, 0);
        glBindTexture(GL_TEXTURE_2D, id[0]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return id[0];
    }
}
