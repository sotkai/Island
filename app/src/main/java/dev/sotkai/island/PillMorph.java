package dev.sotkai.island;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Outline;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.animation.LinearInterpolator;

/**
 * Both windows already have their destination geometry. Only render properties of
 * their children change during a transition. Never move a window holding a live buffer.
 */
final class PillMorph extends ViewOutlineProvider implements ViewTreeObserver.OnPreDrawListener {
    private final Rect clip = new Rect();
    private ValueAnimator animator;
    private View large, small, body, waiting;
    private ViewOutlineProvider originalOutline;
    private boolean originalClip, opening;
    private float radius;
    private float originalLargeRate, originalSmallRate;
    private int width, height, offsetY;
    private Rect folded;
    private Look look;
    private Runnable completed;
    private ViewTreeObserver observer;
    private final Runnable timeout = this::end;

    boolean active() { return animator != null; }

    void start(View previous, View next, Rect before, Rect after, Look style, Runnable done) {
        cancel();
        opening = (long) after.width() * after.height() >= (long) before.width() * before.height();
        large = opening ? next : previous;
        small = opening ? previous : next;
        body = large instanceof Shell shell && shell.getChildCount() > 0 ? shell.getChildAt(0) : null;
        Rect open = opening ? after : before;
        width = open.width();
        height = open.height();
        Rect source = new Rect(opening ? before : after);
        offsetY = large.getParent() instanceof OverlaySurface surface
                ? MorphFrame.startOffset(surface.bounds, open, source) : 0;
        source.offset(0, -offsetY);
        folded = MorphFrame.folded(open, source);
        look = style;
        completed = done;
        radius = style.radius * large.getResources().getDisplayMetrics().density;
        originalOutline = large.getOutlineProvider();
        originalClip = large.getClipToOutline();
        large.setOutlineProvider(this);
        large.setClipToOutline(true);
        if (Build.VERSION.SDK_INT >= 35) {
            // A per-view preference. Android still chooses the display's actual refresh rate.
            originalLargeRate = large.getRequestedFrameRate();
            originalSmallRate = small.getRequestedFrameRate();
            large.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);
            small.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);
        }
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(opening ? style.duration : Math.max(110, style.duration * 4 / 5));
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> frame(a.getAnimatedFraction()));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (a == animator) end();
            }
        });
        // The first frame must show exactly the old view, even on a cold Surface.
        frame(0f);
        waiting = next;
        observer = next.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
        next.postDelayed(timeout, 750);
        next.invalidate();
    }

    @Override public boolean onPreDraw() {
        stopWaiting();
        if (animator != null) animator.start();
        return true;
    }

    private void stopWaiting() {
        if (waiting == null) return;
        if (observer.isAlive()) observer.removeOnPreDrawListener(this);
        else waiting.getViewTreeObserver().removeOnPreDrawListener(this);
        waiting.removeCallbacks(timeout);
        waiting = null;
        observer = null;
    }

    @Override public void getOutline(View view, Outline outline) {
        outline.setRoundRect(clip, Math.min(radius, Math.min(clip.width(), clip.height()) * .5f));
    }

    private void frame(float t) {
        float amount = opening ? IslandMotion.shape(look.motion, t) : IslandMotion.closingSize(look.motion, t);
        MorphFrame.interpolate(clip, folded, width, height, amount);
        large.setTranslationY(offsetY * (1f - Math.min(1f, Math.max(0f, amount))));
        large.invalidateOutline();
        // Never rescale glyphs or re-draw both trees into offscreen Canvas layers.
        // Only the spring's final rebound exceeds the natural size, by at most 1%.
        float extra = opening ? Math.max(0f, amount - 1f) : 0;
        large.setScaleX(1f + extra * .12f);
        large.setScaleY(1f + extra * .2f);
        // Spring positions settle before the end of the timeline. Tie opacity to
        // the actual reveal, including while the user is reversing the motion.
        large.setAlpha(IslandMotion.panelAlpha(amount));
        if (body != null) body.setAlpha(IslandMotion.controlsAlpha(amount));
        small.setAlpha(IslandMotion.alphaOut(amount));
    }

    /** The second tap can return straight to the original compact surface. */
    void reverse() {
        if (waiting != null) end();
        else if (animator != null) animator.reverse();
    }

    private void end() {
        Runnable callback = completed;
        cancel();
        if (callback != null) callback.run();
    }

    void cancel() {
        if (animator == null) return;
        stopWaiting();
        ValueAnimator old = animator;
        animator = null;
        old.removeAllListeners();
        old.removeAllUpdateListeners();
        old.cancel();
        if (Build.VERSION.SDK_INT >= 35) {
            large.setRequestedFrameRate(originalLargeRate);
            small.setRequestedFrameRate(originalSmallRate);
        }
        large.setOutlineProvider(originalOutline);
        large.setClipToOutline(originalClip);
        large.setScaleX(1f);
        large.setScaleY(1f);
        large.setTranslationY(0f);
        large.setAlpha(1f);
        if (body != null) body.setAlpha(1f);
        small.setAlpha(1f);
        originalOutline = null;
        large = small = body = null;
        look = null;
        completed = null;
    }
}
