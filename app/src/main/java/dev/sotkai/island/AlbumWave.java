package dev.sotkai.island;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import java.lang.ref.WeakReference;

@android.annotation.SuppressLint("ViewConstructor")
final class AlbumWave extends View {
    private static final int GRID = 7;
    private static final int BARS = 6;
    private static final long FRAME_MS = 33;

    // At most one weakly held cover, including invalidation on theme or bitmap changes.
    private static WeakReference<Bitmap> last = new WeakReference<>(null);
    private static int lastGeneration, lastBase, lastAccent, lastColor;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Look look;
    private final boolean tint;
    private boolean playing, animate;

    AlbumWave(Context c, Look look, Bitmap artwork, boolean playing, boolean tint) {
        super(c);
        this.look = look;
        this.tint = tint;
        paint.setStrokeCap(Paint.Cap.ROUND);
        bind(artwork, playing);
    }

    void bind(Bitmap artwork, boolean playing) {
        this.playing = playing;
        animate = look.animate && playing;
        int color = look.accent;
        if (tint && artwork != null && !artwork.isRecycled()
                && artwork.getConfig() != Bitmap.Config.HARDWARE) {
            int generation = artwork.getGenerationId();
            if (last.get() != artwork || generation != lastGeneration
                    || lastBase != look.base || lastAccent != color) {
                try { lastColor = extractColor(artwork, look.base, color); }
                catch (RuntimeException unavailable) { lastColor = color; }
                last = new WeakReference<>(artwork);
                lastGeneration = generation;
                lastBase = look.base;
                lastAccent = color;
            }
            color = lastColor;
        }
        paint.setColor(color);
        invalidate();
    }

    private int extractColor(Bitmap bmp, int base, int fallback) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w < 1 || h < 1) return fallback;

        int samples = GRID * GRID;
        int[] pixels = new int[samples];
        int idx = 0;

        for (int y = 0; y < GRID; y++) {
            for (int x = 0; x < GRID; x++) {
                int px = (w * x + w / 2) / GRID;
                int py = (h * y + h / 2) / GRID;
                px = Math.min(px, w - 1);
                py = Math.min(py, h - 1);
                pixels[idx++] = bmp.getPixel(px, py);
            }
        }

        return CoverPalette.choose(pixels, base, fallback);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w < 1 || h < 1) return;

        float strokeWidth = Math.max(1f, w / (BARS * 1.78f));
        float pitch = (w - strokeWidth) / (BARS - 1);
        float midY = h * .5f;
        paint.setStrokeWidth(strokeWidth);
        if (playing) {
            double time = animate ? SystemClock.uptimeMillis() / 300.0 : 1.5;
            for (int i = 0; i < BARS; i++) {
                float x = strokeWidth * .5f + pitch * i;
                double phase = i * 0.6 + time * 2.4;
                double wave = Math.sin(phase) * 0.4 + Math.cos(phase * 1.3 + i) * 0.3 + Math.sin(phase * 0.7) * 0.2;
                float amplitude = (float) (0.25 + 0.75 * (0.5 + 0.5 * wave));
                float barHeight = (h * 0.4f) * amplitude;
                c.drawLine(x, midY - barHeight, x, midY + barHeight, paint);
            }

            if (animate && isAttachedToWindow() && isShown() && getWindowVisibility() == VISIBLE) {
                postInvalidateDelayed(FRAME_MS);
            }
        } else {
            paint.setStrokeWidth(w * .15f);
            c.drawLine(w * .34f, h * .28f, w * .34f, h * .72f, paint);
            c.drawLine(w * .66f, h * .28f, w * .66f, h * .72f, paint);
        }
    }
}
