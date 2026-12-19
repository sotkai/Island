package dev.sotkai.island;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

// Constructed in code with live configuration, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class Dial extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final int color, track;
    private final float stroke;
    private float fraction;

    Dial(Context c, int color, int track, float strokeDp) {
        super(c);
        this.color = color;
        this.track = track;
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
        float pad = stroke / 2 + .5f;
        box.set(pad, pad, getWidth() - pad, getHeight() - pad);
        paint.setColor(track);
        c.drawOval(box, paint);
        paint.setColor(color);
        c.drawArc(box, -90, 360 * fraction, false, paint);
    }
}
