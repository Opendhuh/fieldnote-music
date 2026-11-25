package dev.asciicover;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;

/** A background View. All setters and lifecycle methods belong on the UI thread. */
public final class AsciiCoverView extends GLSurfaceView {
    private final CoverRenderer painter;
    private boolean resumed;
    private boolean attached;
    private boolean scheduled;

    public AsciiCoverView(Context context) { this(context, null); }

    public AsciiCoverView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setEGLContextClientVersion(2);
        setEGLConfigChooser(8, 8, 8, 8, 0, 0);
        setPreserveEGLContextOnPause(true);
        painter = new CoverRenderer(context.getAssets());
        setRenderer(painter);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    /** Supply a read-only, software-backed bitmap, or null for a black background.
     * The caller may drop its reference but must not modify, pool or recycle these pixels. */
    public void setCover(Bitmap bitmap) {
        if (bitmap != null && (bitmap.isRecycled()
                || (Build.VERSION.SDK_INT >= 26 && bitmap.getConfig() == Bitmap.Config.HARDWARE))) {
            throw new IllegalArgumentException("Supply a live software Bitmap (ARGB_8888 recommended)");
        }
        if (painter.cover == bitmap) return;
        painter.cover = bitmap;
        refresh();
    }

    /** Requested cell widths along the short screen dimension, 64..256. */
    public void setColumns(int columns) {
        int count = Math.max(64, Math.min(256, columns));
        if (painter.columns == count) return;
        painter.columns = count;
        refresh();
    }

    /** 0 freezes the unwarped cover. Default 0.65. */
    public void setMotion(float value) {
        float next = unit(value);
        if (painter.motion == next) return;
        painter.motion = next;
        refresh();
    }

    /** Brightness between glyphs as a fraction of local cover color. Default 0.66. */
    public void setPaper(float value) {
        float next = unit(value);
        if (painter.paper == next) return;
        painter.paper = next;
        refresh();
    }

    /** Brightness of just this View. Default 0.90. */
    public void setExposure(float value) {
        float next = unit(value);
        if (painter.exposure == next) return;
        painter.exposure = next;
        refresh();
    }

    /** Optional normalized low-frequency energy, 0..1. Send zero when playback stops. */
    public void setBass(float value) { painter.bass = unit(value); }

    private static float unit(float x) {
        return Float.isNaN(x) ? 0f : Math.max(0f, Math.min(1f, x));
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            scheduled = false;
            if (!shouldAnimate()) return;
            requestRender();
            updateTicker();
        }
    };

    private boolean shouldAnimate() {
        return attached && resumed && isShown() && getWindowVisibility() == View.VISIBLE
                && painter.cover != null && painter.motion > 0f;
    }

    private void updateTicker() {
        if (painter == null) return; // View can dispatch visibility during construction.
        boolean animate = shouldAnimate();
        if (animate && !scheduled) {
            scheduled = true;
            postDelayed(tick, 33L);
        } else if (!animate && scheduled) {
            removeCallbacks(tick);
            scheduled = false;
        }
    }

    private void refresh() {
        if (attached && resumed) requestRender();
        updateTicker();
    }

    @Override public void onResume() {
        if (!resumed) {
            super.onResume();
            resumed = true;
        }
        refresh();
    }

    @Override public void onPause() {
        resumed = false;
        updateTicker();
        super.onPause();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        refresh();
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        updateTicker();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateTicker();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateTicker();
    }
}
