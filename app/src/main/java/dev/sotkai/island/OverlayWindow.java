package dev.sotkai.island;

import android.content.Context;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

/**
 * The outgoing buffer keeps its old position until the incoming surface has drawn.
 * Each surface is only as big as its own island. After the transition the old
 * surface is invisible, empty and non-touchable. Both are reused on later taps.
 */
final class OverlayWindow {
    interface Events {
        void tapped();
        void outside();
        void moved(int x, int y, boolean atEdge);
        default void gesture(IslandGesture.Action action) {}
        default void settled() {}
        void touched(boolean down);
        void visibilityChanged();
        void failure();
    }

    private final Ui ui;
    private final Prefs p;
    private final WindowManager windows;
    private final Events events;
    private final IslandGesture gesture;
    private final PillMorph morph = new PillMorph();
    private final int[] location = new int[2];
    private final Rect frame = new Rect(), content = new Rect();
    private OverlaySurface current, spare;
    private Placement safe;
    private CameraArea camera;
    private Look look;
    private boolean systemAdjusted, visible = true, removed, holding, moving;
    private int startX, startY, nextX, nextY;
    private boolean dragPosted;
    private float downX, downY;
    private final Runnable dragFrame = () -> {
        dragPosted = false;
        if (moving && holding) current.moveTo(nextX, nextY);
    };

    OverlayWindow(Context context, Prefs prefs, Events events) {
        ui = new Ui(context);
        p = prefs;
        this.events = events;
        windows = context.getSystemService(WindowManager.class);
        current = new OverlaySurface(context, this, windows);
        spare = new OverlaySurface(context, this, windows);
        gesture = new IslandGesture(ui.density, ViewConfiguration.get(context).getScaledTouchSlop(),
                ViewConfiguration.getLongPressTimeout());
        recomputeBounds();
    }

    void recomputeBounds() {
        cancelGesture();
        endMorph();
        camera = CameraArea.read(ui.c, windows, null);
        safe = camera.safe;
        systemAdjusted = false;
    }

    LensGeometry lens(Look style) {
        if (systemAdjusted || !p.centered()) return null;
        LensGeometry result = camera.lens(p.lensMode(), p.number(Prefs.LENS_Y, 0),
                p.number(Prefs.LENS_GAP, 32), style.scale);
        return result.active ? result : null;
    }

    int contentWidth() { return Math.max(1, Math.min(camera.safe.width() - ui.dp(20), ui.dp(420))); }
    boolean fullscreen() { return current.immersive; }
    boolean busy() { return holding; }
    boolean transitioning() { return morph.active(); }
    OverlaySurface surface() { return current; }

    void insetsChanged(OverlaySurface source) {
        if (!removed && source == current) source.post(events::visibilityChanged);
    }

    void laidOut(OverlaySurface source) {
        if (source != current || source.lens == null || systemAdjusted || !visible || holding
                || moving || removed || !source.isShown() || morph.active()) return;
        source.getLocationOnScreen(location);
        if (Math.abs(location[0] - source.bounds.left) <= ui.dp(3)
                && Math.abs(location[1] - source.bounds.top) <= ui.dp(5)) return;
        // Give a newly added window one composition before treating an OEM inset as permanent.
        View expected = source.child;
        source.postOnAnimation(() -> {
            if (source != current || expected != current.child || holding || !visible
                    || systemAdjusted || removed || !source.isShown() || morph.active()) return;
            source.getLocationOnScreen(location);
            if (Math.abs(location[0] - source.bounds.left) > ui.dp(3)
                    || Math.abs(location[1] - source.bounds.top) > ui.dp(5)) {
                systemAdjusted = true;
                events.visibilityChanged();
            }
        });
    }

    void failed() { if (!removed) events.failure(); }

    private void cancelGesture() {
        if (holding && current.expanded && current.child != null) {
            long now = SystemClock.uptimeMillis();
            MotionEvent end = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
            try { current.dispatchContent(end); }
            finally { end.recycle(); }
        }
        current.removeCallbacks(dragFrame);
        dragPosted = holding = moving = false;
        gesture.cancel();
        if (current.child != null) {
            current.child.setPressed(false);
            resetPull(false);
        }
    }

    void visible(boolean show) {
        if (removed || visible == show) return;
        visible = show;
        if (!show) {
            cancelGesture();
            endMorph();
            current.hideSurface(false);
        } else if (current.child != null) current.showSurface();
    }

    void clear() {
        visible(false);
        current.hideSurface(true);
    }

    void show(View view, boolean big, boolean edge, Look style, boolean motion) {
        show(view, big, edge, style, motion, null);
    }

    void show(View view, boolean big, boolean edge, Look style, boolean motion, LensGeometry lens) {
        show(view, big, edge, style, motion, lens, false);
    }

    void showDot(Look style, LensGeometry placement, boolean motion) {
        View hole = new View(ui.c);
        int diameter = IdleCamera.diameter(placement, ui.density);
        hole.setMinimumWidth(diameter);
        hole.setMinimumHeight(diameter);
        hole.setBackground(ui.box(0xff000000, 60));
        hole.setContentDescription("Показать остров");
        show(hole, false, false, style, motion, placement, true);
    }

    private void swap() {
        OverlaySurface old = current;
        current = spare;
        spare = old;
        current.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        spare.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    private void show(View next, boolean big, boolean edge, Look style, boolean motion,
                      LensGeometry placement, boolean dot) {
        if (removed) return;
        look = style;
        if (holding && current.child != next) cancelGesture();
        measureTarget(next, big, edge, placement, dot, style);
        if (morph.active() && motion && style.animate && next == spare.child && spare.bounds.equals(frame)) {
            swap();
            pendingResize = false;
            morph.reverse();
            return;
        }
        endMorph();
        if (next == current.child && current.bounds.equals(frame) && current.content.equals(content)) {
            if (visible) current.showSurface();
            return;
        }
        resetPull(false);
        boolean exchange = current.ready() && next != current.child && visible
                && (current.expanded != big || current.bounds.left != frame.left
                || current.bounds.top != frame.top || current.bounds.width() != frame.width());
        boolean animate = exchange && motion && style.animate;
        if (!big) {
            next.setOnClickListener(v -> { if (v == current.child && visible) events.tapped(); });
            next.setFocusable(true);
        }
        if (exchange) swap();
        current.bind(next, frame, content, big, edge, dot, placement);
        if (!visible) return;
        if (!current.showSurface()) {
            if (exchange) spare.hideSurface(true);
            return;
        }
        if (animate) {
            morph.start(spare.child, next, spare.content, current.content, style, this::settled);
        } else if (exchange) spare.hideSurface(true);
    }

    private void settled() {
        if (removed) return;
        spare.hideSurface(true);
        if (pendingResize) { pendingResize = false; resize(); }
        laidOut(current);
        events.settled();
    }

    private void endMorph() {
        if (!morph.active()) return;
        morph.cancel();
        pendingResize = false;
        spare.hideSurface(true);
    }

    void resize() {
        if (current.child == null || removed) return;
        if (morph.active()) {
            pendingResize = true;
            return;
        }
        show(current.child, current.expanded, current.edge, look, false, current.lens, current.dot);
    }

    private boolean pendingResize;

    void preparePanel(View panel, Look style) {
        Placement area = usable(true, null, style);
        measure(panel, true, false, false, ui.dp(6), area);
    }

    private Placement usable(boolean reserve, LensGeometry placement, Look style) {
        LensGeometry reserved = placement == null && reserve ? lens(style) : null;
        return reserved == null ? camera.safe : new Placement(camera.safe.left,
                Math.max(camera.safe.top, reserved.safeTop), camera.safe.right, camera.safe.bottom);
    }

    private void measure(View child, boolean big, boolean edge, boolean dot, int margin, Placement area) {
        int limit = Math.max(1, area.height() - 2 * margin - ui.dp(4));
        int width = dot ? child.getMinimumWidth() : edge ? ui.dp(16) : contentWidth();
        child.measure(View.MeasureSpec.makeMeasureSpec(width,
                        big || edge || dot ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(dot ? child.getMinimumHeight() : limit,
                        dot ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
    }

    private void measureTarget(View view, boolean big, boolean edge, LensGeometry lens,
                               boolean dot, Look style) {
        int margin = edge || lens != null ? 0 : ui.dp(6);
        safe = usable(!edge, lens, style);
        measure(view, big, edge, dot, margin, safe);
        int w = Math.max(1, view.getMeasuredWidth()), h = Math.max(1, view.getMeasuredHeight());
        int width = w + 2 * margin, height = h + 2 * margin;
        int x, y;
        if (dot && lens != null) {
            width = Math.max(width, ui.dp(44));
            x = lens.anchorX(width);
            y = Math.max(0, lens.centerY - h / 2);
            height = Math.max(height, camera.statusHeight - y + ui.dp(15));
        } else if (lens != null) {
            x = lens.anchorX(width);
            y = lens.anchorY();
            height = lens.touchHeight(height, camera.statusHeight, ui.density, style.scale);
        } else {
            x = safe.x(p.number(Prefs.X, 500), width);
            y = safe.y(p.number(Prefs.Y, 0), height);
        }
        // Reserve the short path between the lens and the controls in this same
        // surface. Its bounds stay fixed even when a transition reverses direction.
        LensGeometry anchor = big ? lens(style) : null;
        int top = anchor == null ? y : Math.min(y, anchor.anchorY());
        frame.set(x, top, x + width, y + height);
        int left = x + (width - w) / 2;
        content.set(left, y + margin, left + w, y + margin + h);
    }

    void remove() {
        removed = true;
        cancelGesture();
        morph.cancel();
        current.release();
        spare.release();
    }

    private void resetPull(boolean spring) {
        View child = current.child;
        if (child == null) return;
        child.animate().cancel();
        if (spring && look.animate && (child.getScaleX() != 1f || child.getScaleY() != 1f)) {
            child.animate().scaleX(1).scaleY(1).setDuration(130)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        } else {
            child.setScaleX(1f);
            child.setScaleY(1f);
        }
    }

    private void dragTo(float dx, float dy, boolean last) {
        nextX = Look.clamp(startX + Math.round(dx), safe.left, safe.right - current.bounds.width());
        nextY = Look.clamp(startY + Math.round(dy), safe.top, safe.bottom - current.bounds.height());
        if (last) {
            current.removeCallbacks(dragFrame);
            dragPosted = false;
            current.moveTo(nextX, nextY);
        } else if (!dragPosted) {
            dragPosted = true;
            current.postOnAnimation(dragFrame);
        }
    }

    boolean dispatch(OverlaySurface source, MotionEvent event) {
        if (!visible || removed || source.getVisibility() != View.VISIBLE || source.child == null) return false;
        int action = event.getActionMasked();
        if (source != current) {
            if (action == MotionEvent.ACTION_DOWN && morph.active()) {
                if (current.expanded) events.outside();
                else if (spare.expanded && current.bounds.contains((int) event.getRawX(), (int) event.getRawY()))
                    events.tapped();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_OUTSIDE) {
            events.outside();
            return false;
        }
        if (action != MotionEvent.ACTION_DOWN && !holding) return false;
        if (action == MotionEvent.ACTION_DOWN) {
            if (current.expanded && event.getY() < current.content.top - current.bounds.top - ui.dp(6)) {
                // The reveal strip over the lens has no buttons. Treat it like a tap outside.
                events.outside();
                return true;
            }
            if (morph.active() && current.expanded && !spare.expanded &&
                    spare.bounds.contains((int) event.getRawX(), (int) event.getRawY())) {
                events.outside();
                return true;
            }
            holding = true;
            events.touched(true);
        }
        boolean ending = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        if (current.expanded) {
            // Always consume the stream for padding and non-clickable regions too.
            current.dispatchContent(event);
            if (ending) {
                holding = false;
                events.touched(false);
            }
            return true;
        }
        if (ending) {
            holding = false;
            events.touched(false);
        }
        View child = current.child;
        float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                if (!morph.active()) resetPull(false);
                startX = current.bounds.left;
                startY = current.bounds.top;
                downX = event.getRawX();
                downY = event.getRawY();
                moving = false;
                child.setPressed(true);
                gesture.begin(downX, downY, event.getEventTime(),
                        !current.edge && p.has(Prefs.GESTURES), p.has(Prefs.LOCKED));
            }
            case MotionEvent.ACTION_POINTER_DOWN -> {
                boolean restore = moving;
                cancelGesture();
                if (restore) resize();
                events.touched(false);
            }
            case MotionEvent.ACTION_MOVE -> {
                if (gesture.move(event.getRawX(), event.getRawY(), event.getEventTime())
                        == IslandGesture.Action.DRAG) {
                    if (!moving) {
                        endMorph();
                        resetPull(false);
                        child.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    }
                    moving = true;
                    dragTo(dx, dy, false);
                } else if (look.animate && gesture.swiping() && !morph.active()) {
                    float pull = IslandGesture.resistance(dy, ui.dp(52)) / ui.dp(52);
                    float side = Math.abs(IslandGesture.resistance(dx, ui.dp(60))) / ui.dp(60);
                    child.setPivotX(child.getWidth() / 2f);
                    child.setPivotY(0);
                    child.setScaleY(1 + .08f * pull - .03f * side);
                    child.setScaleX(1 - .025f * side);
                }
            }
            case MotionEvent.ACTION_UP -> {
                child.setPressed(false);
                IslandGesture.Action result = gesture.end(event.getRawX(), event.getRawY(), event.getEventTime());
                if (!morph.active()) resetPull(result == IslandGesture.Action.NONE);
                moving = false;
                if (result == IslandGesture.Action.DRAG) {
                    dragTo(dx, dy, true);
                    boolean atEdge = current.bounds.left <= safe.left + ui.dp(2)
                            || current.bounds.right >= safe.right - ui.dp(2);
                    int x = safe.saveX(current.bounds.left, current.bounds.width());
                    int y = safe.saveY(current.bounds.top, current.bounds.height());
                    if (!atEdge && y < 15 && Math.abs(x - 500) < 85) { x = 500; y = 0; }
                    events.moved(atEdge ? x < 500 ? 0 : 1000 : x, y, atEdge);
                } else if (result == IslandGesture.Action.TAP) child.performClick();
                else if (result != IslandGesture.Action.NONE) events.gesture(result);
            }
            case MotionEvent.ACTION_CANCEL -> {
                gesture.cancel();
                if (!morph.active()) resetPull(true);
                child.setPressed(false);
                current.removeCallbacks(dragFrame);
                dragPosted = false;
                if (moving) resize();
                moving = false;
            }
            default -> { }
        }
        return true;
    }
}
