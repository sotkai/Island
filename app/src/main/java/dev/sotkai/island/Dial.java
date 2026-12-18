package dev.sotkai.island;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

// Constructed in code with live configuration, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class Dial extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final int color, track;
    private final boolean bars, animate;
    private final float stroke;
    private float fraction;

    Dial(Context c, int color, int track, float strokeDp) {
        this(c, color, track, strokeDp, false, false);
    }

    static Dial bars(Context c, Look look, boolean playing) {
        return new Dial(c, look.accent, 0, 2, true, look.animate && playing);
    }

    private Dial(Context c, int color, int track, float strokeDp, boolean bars, boolean animate) {
        super(c);
        this.color = color;
        this.track = track;
        this.bars = bars;
        this.animate = animate;
        this.stroke = strokeDp * getResources().getDisplayMetrics().density;
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
    }

    void setProgress(float value) {
        value = Math.max(0, Math.min(1, value));
        if (fraction == value) return;
        fraction = value;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), mid = h / 2;
        float pad = stroke / 2 + .5f;
        if (!bars) {
            box.set(pad, pad, w - pad, h - pad);
            paint.setColor(track);
            c.drawOval(box, paint);
            paint.setColor(color);
            c.drawArc(box, -90, 360 * fraction, false, paint);
        } else {
            paint.setColor(color);
            double time = animate ? SystemClock.uptimeMillis() / 145.0 : 1.3;
            for (int i = 0; i < 5; i++) {
                float x = pad + (w - 2 * pad) * i / 4f;
                double pulse = Math.abs(Math.sin(time + i * 1.4) * .65 + Math.cos(time * .54 + i) * .35);
                float a = (mid - pad) * (float) (.22 + .78 * pulse);
                c.drawLine(x, mid - a, x, mid + a, paint);
            }
            if (animate && isShown() && getWindowVisibility() == VISIBLE) postInvalidateDelayed(48);
        }
    }
}
