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
    private boolean originalClip, opening, interactive, fitBody;
    private float amount, pulled, foldedScale, shiftX, shiftY;
    private float radius;
    private float originalLargeRate, originalSmallRate;
    private int width, height, offsetY;
    private Rect folded;
    private Look look;
    private Runnable completed, handoff;
    private ViewTreeObserver observer;
    private final Runnable timeout = this::end;

    boolean active() { return large != null; }
    boolean interactive() { return interactive; }

    boolean acceptsControls(View view, float x, float y) {
        if (large != view) return true;
        return waiting == null && (body == null || IslandMotion.controlsAlpha(amount) >= .5f)
                && clip.contains((int) x, (int) (y - large.getTranslationY()));
    }

    void start(View previous, View next, Rect before, Rect after, Look style, boolean direct, Runnable done) {
        cancel();
        opening = (long) after.width() * after.height() >= (long) before.width() * before.height();
        interactive = direct;
        pulled = 0f;
        large = opening ? next : previous;
        small = opening ? previous : next;
        body = large instanceof Shell shell && shell.getChildCount() > 0 ? shell.getChildAt(0) : null;
        fitBody = body != null && large.getParent() instanceof OverlaySurface parent && parent.expanded;
        Rect open = opening ? after : before;
        width = open.width();
        height = open.height();
        Rect source = new Rect(opening ? before : after);
        offsetY = large.getParent() instanceof OverlaySurface surface
                ? MorphFrame.startOffset(surface.bounds, open, source) : 0;
        source.offset(0, -offsetY);
        folded = MorphFrame.folded(open, source);
        // Fit the whole panel into the moving outline. Use the continuous
        // position here: rounding it to the mask's pixels would shake text.
        foldedScale = Math.min((float) folded.width() / width, (float) folded.height() / height);
        shiftX = folded.exactCenterX() - width * .5f;
        shiftY = folded.exactCenterY() - height * .5f;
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
        // The first frame must show exactly the old view, even on a cold Surface.
        frame(opening ? 0f : 1f);
        waiting = next;
        observer = next.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
        next.postDelayed(timeout, 750);
        next.invalidate();
    }

    @Override public boolean onPreDraw() {
        if (!active() || waiting == null || handoff != null) return true;
        float first = opening ? pulled : 1f - pulled;
        if (interactive && (opening ? first > IslandMotion.OVERLAP : first < IslandMotion.OVERLAP)) {
            // A fast first MOVE can skip the overlap entirely. Both windows
            // have independent render queues. Keep the source visible until
            // the destination's first opaque frame has actually been submitted.
            frame(IslandMotion.OVERLAP);
            handoff = new Runnable() {
                @Override public void run() {
                    if (this == handoff) ready();
                }
            };
            if (Build.VERSION.SDK_INT >= 29 && waiting.isHardwareAccelerated()) {
                waiting.getViewTreeObserver().registerFrameCommitCallback(handoff);
                waiting.postDelayed(handoff, 100); // Vendor renderers may drop the callback.
            } else waiting.postOnAnimation(handoff);
        } else ready();
        return true;
    }

    private void ready() {
        stopWaiting();
        if (interactive) pull(pulled);
        else if (active()) animate();
    }

    void pull(float progress) {
        if (!interactive) return;
        pulled = progress;
        // The finger can travel a long way while the incoming window is attaching.
        if (waiting == null) frame(opening ? progress : 1f - progress);
    }

    void release(boolean commit) {
        if (!interactive) return;
        interactive = false;
        if (!commit) reverse();
        else if (waiting == null) animate();
    }

    private void animate() {
        stopAnimator();
        float from = amount;
        int millis = IslandMotion.settleMillis(opening, look.duration, from);
        if (millis == 0) { end(); return; }
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(millis);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a ->
                frame(IslandMotion.settle(look.motion, opening, from, a.getAnimatedFraction())));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (a == animator) end();
            }
        });
        animator.start();
    }

    private void stopWaiting() {
        if (waiting == null) return;
        if (!observer.isAlive()) observer = waiting.getViewTreeObserver();
        observer.removeOnPreDrawListener(this);
        if (handoff != null) {
            if (Build.VERSION.SDK_INT >= 29) observer.unregisterFrameCommitCallback(handoff);
            waiting.removeCallbacks(handoff);
            handoff = null;
        }
        waiting.removeCallbacks(timeout);
        waiting = null;
        observer = null;
    }

    @Override public void getOutline(View view, Outline outline) {
        outline.setRoundRect(clip, Math.min(radius, Math.min(clip.width(), clip.height()) * .5f));
    }

    private void frame(float size) {
        amount = size;
        MorphFrame.interpolate(clip, folded, width, height, amount);
        float remaining = 1f - Math.min(1f, Math.max(0f, amount));
        large.setTranslationY(offsetY * remaining);
        large.invalidateOutline();
        // Only the spring's final rebound exceeds the natural size, by at most 1%.
        float extra = Math.max(0f, amount - 1f);
        large.setScaleX(1f + extra * .12f);
        large.setScaleY(1f + extra * .2f);
        // Spring positions settle before the end of the timeline. Tie opacity to
        // the actual reveal, including while the user is reversing the motion.
        large.setAlpha(IslandMotion.panelAlpha(amount));
        if (body != null) {
            if (fitBody) transformBody(remaining);
            body.setAlpha(IslandMotion.controlsAlpha(amount));
        }
        small.setAlpha(IslandMotion.alphaOut(amount));
    }

    private void transformBody(float remaining) {
        // Transform one display list. Android uses the same matrix to route
        // touches to visible children. No layout pass or temporary bitmap.
        float scale = IslandMotion.mix(1f, foldedScale, remaining);
        body.setScaleX(scale);
        body.setScaleY(scale);
        body.setTranslationX(shiftX * remaining);
        body.setTranslationY(shiftY * remaining);
    }

    /** The second tap can return straight to the original compact surface. */
    void reverse() {
        if (!active()) return;
        if (waiting != null) { end(); return; }
        opening = !opening;
        animate();
    }

    private void end() {
        Runnable callback = completed;
        cancel();
        if (callback != null) callback.run();
    }

    private void stopAnimator() {
        if (animator == null) return;
        ValueAnimator old = animator;
        animator = null;
        old.removeAllListeners();
        old.removeAllUpdateListeners();
        old.cancel();
    }

    void cancel() {
        if (!active()) return;
        stopWaiting();
        stopAnimator();
        interactive = false;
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
        if (body != null) {
            if (fitBody) transformBody(0f);
            body.setAlpha(1f);
        }
        small.setAlpha(1f);
        originalOutline = null;
        large = small = body = null;
        look = null;
        completed = null;
    }
}
