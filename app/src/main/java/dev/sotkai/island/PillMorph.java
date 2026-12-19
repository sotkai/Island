package dev.sotkai.island;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class PillMorph {
    private final View host;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();
    private final android.graphics.Path mask = new android.graphics.Path();
    private ValueAnimator animator;
    private View previous;
    private View next;
    private RectF from;
    private RectF to;
    private Look look;
    private Runnable completed;
    private float fraction;
    private float shape;
    private boolean cancelled;

    PillMorph(View host) {
        this.host = host;
    }

    void start(View previous, View next, RectF from, RectF to, Look look, Runnable completed) {
        cancel();
        this.previous = previous;
        this.next = next;
        this.from = from;
        this.to = to;
        this.look = look;
        this.completed = completed;
        this.fraction = 0f;
        this.shape = 0f;
        this.cancelled = false;

        int duration = look.duration > 0 ? look.duration : 270;
        if (look.motion == 3) {
            finish();
            return;
        }

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(look.motion == 0 ? duration : Math.round(duration * 1.32f));
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(anim -> {
            fraction = (float) anim.getAnimatedValue();
            shape = IslandMotion.shape(look.motion, fraction);
            host.invalidate();
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!cancelled) finish();
            }
        });
        animator.start();
    }

    void draw(Canvas c) {
        if (animator == null || previous == null || next == null) return;

        float f = Math.min(shape, 1f);
        float over = Math.max(0f, shape - 1f);
        pillRect.set(IslandMotion.mix(from.left, to.left, f),
                IslandMotion.mix(from.top, to.top, f), IslandMotion.mix(from.right, to.right, f),
                IslandMotion.mix(from.bottom, to.bottom, f));
        float stretch = over * (to.height() >= from.height() ? 1f : -1f);
        // A small, top-anchored rebound keeps the lens clear and text at natural size.
        pillRect.inset(-to.width() * .19f * stretch, 0);
        pillRect.bottom += to.height() * .52f * stretch;
        float radius = Math.min(look.radius * host.getResources().getDisplayMetrics().density,
                Math.min(pillRect.height(), pillRect.width()) * .5f);
        mask.rewind();
        mask.addRoundRect(pillRect, radius, radius, android.graphics.Path.Direction.CW);
        int save = c.save();
        c.clipPath(mask);
        paint.setColor(look.base);
        paint.setAlpha(Math.round(255 * look.opacity));
        c.drawRoundRect(pillRect, radius, radius, paint);
        float oldAlpha = IslandMotion.alphaOut(fraction);
        float newAlpha = IslandMotion.alphaIn(fraction);
        float shift = Math.min(24 * host.getResources().getDisplayMetrics().density,
                Math.abs(to.height() - from.height()) * .12f);
        if (to.height() < from.height()) shift = -shift;
        render(c, previous, from, oldAlpha, (1 - oldAlpha) * shift);
        render(c, next, to, newAlpha, -(1 - newAlpha) * shift);
        c.restoreToCount(save);
    }

    private static void render(Canvas c, View layer, RectF bounds, float alpha, float dy) {
        if (alpha <= .002f) return;
        int save = c.save();
        c.translate(bounds.left, bounds.top + dy);
        if (alpha < .999f) c.saveLayerAlpha(0, 0, bounds.width(), bounds.height(),
                Math.round(255 * alpha));
        layer.draw(c);
        c.restoreToCount(save);
    }

    boolean active() {
        return animator != null;
    }

    void cancel() {
        cancelled = true;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        cleanup();
    }

    private void finish() {
        Runnable end = completed;
        animator = null;
        cleanup();
        if (end != null) end.run();
    }

    private void cleanup() {
        previous = null;
        next = null;
        from = null;
        to = null;
        look = null;
        completed = null;
        fraction = 0f;
        shape = 0f;
    }
}
