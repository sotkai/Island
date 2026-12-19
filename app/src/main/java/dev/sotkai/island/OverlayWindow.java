package dev.sotkai.island;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;

/** Exactly one small touchable window. The rest of the screen remains owned by the app below. */
// Constructed in code with live configuration, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class OverlayWindow extends FrameLayout {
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
    private final WindowManager.LayoutParams params;
    private final Events events;
    private final IslandGesture gesture;
    private final PillMorph morph = new PillMorph(this);
    private final Rect lastFrame = new Rect();
    private int lastFlags;
    private Rect target;
    private View outgoing;
    private boolean dot;
    private boolean pullEnabled;
    private final int[] location = new int[2];
    private Placement safe;
    private CameraArea camera;
    private LensGeometry lens;
    private boolean systemAdjusted;
    private float scale;
    private int margin, startX, startY;
    private float downX, downY;
    private boolean moving, expanded, docked, immersive, attached, holding;
    private View child;

    // x is an absolute display coordinate, including when the system locale uses RTL.
    @SuppressLint("RtlHardcoded")
    OverlayWindow(Context context, Prefs prefs, Events events) {
        super(context);
        ui = new Ui(context);
        p = prefs;
        this.events = events;
        windows = context.getSystemService(WindowManager.class);
        gesture = new IslandGesture(ui.density, ViewConfiguration.get(context).getScaledTouchSlop(),
                ViewConfiguration.getLongPressTimeout());
        setClipChildren(false);
        setClipToPadding(false);
        params = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.setTitle("Island");
        if (Build.VERSION.SDK_INT >= 30) {
            params.setFitInsetsTypes(0);
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        setOnApplyWindowInsetsListener((v, insets) -> {
            boolean next = Build.VERSION.SDK_INT >= 30 &&
                    !insets.isVisible(WindowInsets.Type.statusBars());
            if (immersive != next) {
                immersive = next;
                post(events::visibilityChanged);
            }
            return insets;
        });
        recomputeBounds();
    }

    void recomputeBounds() {
        cancelGesture();
        endMorph();
        camera = CameraArea.read(getContext(), windows, null);
        safe = camera.safe;
        systemAdjusted = false;
    }

    LensGeometry lens(Look look) {
        if (systemAdjusted || !p.centered()) return null;
        LensGeometry result = camera.lens(p.lensMode(), p.number(Prefs.LENS_Y, 0),
                p.number(Prefs.LENS_GAP, 32), look.scale);
        return result.active ? result : null;
    }

    int contentWidth() { return Math.max(1, Math.min(safe.width() - ui.dp(20), ui.dp(420))); }
    boolean fullscreen() { return immersive; }
    boolean busy() { return holding; }
    boolean transitioning() { return morph.active(); }

    // A rotation or a hidden overlay can end an input stream without an ACTION_UP.
    private void cancelGesture() {
        if (holding && expanded && child != null) {
            long now = android.os.SystemClock.uptimeMillis();
            MotionEvent end = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
            try { super.dispatchTouchEvent(end); }
            finally { end.recycle(); }
        }
        holding = false;
        moving = false;
        gesture.cancel();
        if (child != null) {
            child.setPressed(false);
            resetPull(false);
        }
    }

    void visible(boolean show) {
        if (!show) {
            cancelGesture();
            endMorph();
        }
        setVisibility(show ? VISIBLE : INVISIBLE);
        if (!attached) return;
        int flags = params.flags;
        if (show) params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (params.flags != flags) update();
    }

    void show(View next, boolean big, boolean edge, Look look, boolean motion) {
        show(next, big, edge, look, motion, null);
    }

    void show(View next, boolean big, boolean edge, Look look, boolean motion, LensGeometry placement) {
        show(next, big, edge, look, motion, placement, false);
    }

    void showDot(Look look, LensGeometry placement, boolean motion) {
        View hole = new View(getContext());
        int diameter = IdleCamera.diameter(placement, ui.density);
        hole.setMinimumWidth(diameter);
        hole.setMinimumHeight(diameter);
        hole.setBackground(ui.box(0xff000000, 60));
        hole.setContentDescription("Показать остров");
        show(hole, false, false, look, motion, placement, true);
    }

    private void show(View next, boolean big, boolean edge, Look look, boolean motion,
                      LensGeometry placement, boolean dotMode) {
        endMorph();
        boolean animate = motion && look.animate && attached && child != null
                && child.isLaidOut() && getVisibility() == VISIBLE;
        Rect before = animate ? bounds() : null;
        Rect oldContent = animate ? contentBounds() : null;
        View previous = child;
        resetPull(false);
        if (!animate) removeAllViews();
        child = next;
        dot = dotMode;
        pullEnabled = look.animate && p.has(Prefs.GESTURES);
        expanded = big;
        docked = edge;
        lens = placement;
        scale = look.scale;
        margin = edge || lens != null ? 0 : ui.dp(6);
        LensGeometry reserved = lens == null && !edge ? lens(look) : null;
        safe = reserved == null ? camera.safe : new Placement(camera.safe.left,
                Math.max(camera.safe.top, reserved.safeTop), camera.safe.right, camera.safe.bottom);
        child.setClickable(!big);
        if (!big) {
            child.setOnClickListener(v -> events.tapped());
            child.setFocusable(true);
        }
        addView(child, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                lens == null ? Gravity.CENTER : Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        measureTarget();
        if (animate) {
            Rect after = bounds();
            MorphFrame frame = MorphFrame.between(before, after, oldContent, contentBounds(),
                    camera.width, camera.height);
            if (frame != null) {
                target = after;
                outgoing = previous;
                previous.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                setBounds(frame.window);
                update();
                morph.start(previous, next, frame.from, frame.to, look, () -> {
                    endMorph();
                    update();
                    events.settled();
                });
                return;
            }
            removeView(previous);
        }
        update();
    }

    private Rect bounds() {
        return new Rect(params.x, params.y, params.x + params.width, params.y + params.height);
    }

    private Rect contentBounds() {
        int left = params.x + (params.width - child.getMeasuredWidth()) / 2;
        int top = params.y + margin;
        return new Rect(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
    }

    private void setBounds(Rect frame) {
        params.x = frame.left;
        params.y = frame.top;
        params.width = frame.width();
        params.height = frame.height();
    }

    private void endMorph() {
        if (target == null) return;
        morph.cancel();
        if (outgoing != null) removeView(outgoing);
        setBounds(target);
        outgoing = null;
        target = null;
        requestLayout();
        invalidate();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        if (morph.active()) morph.draw(canvas);
        else super.dispatchDraw(canvas);
    }

    void resize() {
        if (child == null) return;
        endMorph();
        measureTarget();
        update();
    }

    private void measureTarget() {
        int limit = Math.max(1, safe.height() - margin * 2 - ui.dp(4));
        // A plain View fills both AT_MOST limits, even with a minimum diameter.
        // Keep the black disk and its transparent touch strip local to the camera.
        if (dot) {
            child.measure(MeasureSpec.makeMeasureSpec(child.getMinimumWidth(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(child.getMinimumHeight(), MeasureSpec.EXACTLY));
        } else {
            int width = docked ? ui.dp(16) : contentWidth();
            child.measure(MeasureSpec.makeMeasureSpec(width, expanded || docked ? MeasureSpec.EXACTLY :
                    MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        }
        LayoutParams layout = (LayoutParams) child.getLayoutParams();
        layout.width = child.getMeasuredWidth();
        layout.height = child.getMeasuredHeight();
        child.setLayoutParams(layout);
        params.width = child.getMeasuredWidth() + margin * 2;
        params.height = child.getMeasuredHeight() + margin * 2;
        if (dot && lens != null) {
            params.width = Math.max(params.width, ui.dp(44));
            params.x = lens.anchorX(params.width);
            params.y = Math.max(0, lens.centerY - child.getMeasuredHeight() / 2);
            params.height = Math.max(params.height, camera.statusHeight - params.y + ui.dp(15));
        } else if (lens != null) {
            params.x = lens.anchorX(params.width);
            params.y = lens.anchorY();
            params.height = lens.touchHeight(params.height, camera.statusHeight, ui.density, scale);
        } else {
            params.x = safe.x(p.number(Prefs.X, 500), params.width);
            params.y = safe.y(p.number(Prefs.Y, 0), params.height);
        }
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (lens == null || systemAdjusted || !attached || moving || holding || !isShown()
                || morph.active()) return;
        getLocationOnScreen(location);
        if (Math.abs(location[0] - params.x) > ui.dp(3)
                || Math.abs(location[1] - params.y) > ui.dp(5)) {
            // Some OEMs force all third-party overlays out of the system bar.
            systemAdjusted = true;
            post(events::visibilityChanged);
        }
    }

    private void update() {
        if (attached && lastFrame.left == params.x && lastFrame.top == params.y
                && lastFrame.width() == params.width && lastFrame.height() == params.height
                && lastFlags == params.flags) return;
        try {
            if (attached) windows.updateViewLayout(this, params);
            else {
                windows.addView(this, params);
                attached = true;
            }
            lastFrame.set(params.x, params.y, params.x + params.width, params.y + params.height);
            lastFlags = params.flags;
        } catch (SecurityException | WindowManager.BadTokenException |
                 WindowManager.InvalidDisplayException | IllegalArgumentException denied) {
            events.failure();
        }
    }

    void remove() {
        cancelGesture();
        endMorph();
        if (child != null) child.animate().cancel();
        if (attached) {
            try { windows.removeViewImmediate(this); } catch (IllegalArgumentException ignored) { }
            attached = false;
        }
    }

    private void resetPull(boolean spring) {
        if (child == null) return;
        child.animate().cancel();
        if (spring && pullEnabled) {
            child.animate().scaleX(1).scaleY(1).setDuration(155)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(.8f)).start();
        } else {
            child.setScaleX(1);
            child.setScaleY(1);
        }
    }

    private void dragTo(float dx, float dy) {
        params.x = Look.clamp(startX + Math.round(dx), safe.left, safe.right - params.width);
        params.y = Look.clamp(startY + Math.round(dy), safe.top, safe.bottom - params.height);
        update();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (getVisibility() != VISIBLE) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_OUTSIDE) {
            events.outside();
            return false;
        }
        if (morph.active()) return true;
        if (action != MotionEvent.ACTION_DOWN && !holding) return false;
        if (action == MotionEvent.ACTION_DOWN) {
            holding = true;
            events.touched(true);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            holding = false;
            events.touched(false);
        }
        if (expanded || child == null) return super.dispatchTouchEvent(event);
        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                resetPull(false);
                startX = params.x;
                startY = params.y;
                downX = event.getRawX();
                downY = event.getRawY();
                moving = false;
                child.setPressed(true);
                gesture.begin(downX, downY, event.getEventTime(),
                        !docked && p.has(Prefs.GESTURES), p.has(Prefs.LOCKED));
            }
            case MotionEvent.ACTION_POINTER_DOWN -> {
                boolean restore = moving;
                cancelGesture();
                if (restore) resize();
                events.touched(false);
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                if (gesture.move(event.getRawX(), event.getRawY(), event.getEventTime())
                        == IslandGesture.Action.DRAG) {
                    if (!moving) {
                        resetPull(false);
                        child.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    }
                    moving = true;
                    dragTo(dx, dy);
                } else if (pullEnabled && !docked) {
                    float pull = IslandGesture.resistance(dy, ui.dp(52)) / ui.dp(52);
                    float side = Math.abs(IslandGesture.resistance(dx, ui.dp(60))) / ui.dp(60);
                    child.setPivotX(child.getWidth() / 2f);
                    child.setPivotY(0);
                    child.setScaleY(1 + .19f * pull - .06f * side);
                    child.setScaleX(1 - .045f * side);
                }
            }
            case MotionEvent.ACTION_UP -> {
                child.setPressed(false);
                IslandGesture.Action result = gesture.end(event.getRawX(), event.getRawY(), event.getEventTime());
                resetPull(result == IslandGesture.Action.NONE);
                if (result == IslandGesture.Action.DRAG) {
                    dragTo(event.getRawX() - downX, event.getRawY() - downY);
                    boolean atEdge = params.x <= safe.left + ui.dp(2)
                            || params.x + params.width >= safe.right - ui.dp(2);
                    int x = safe.saveX(params.x, params.width);
                    int y = safe.saveY(params.y, params.height);
                    if (!atEdge && y < 15 && Math.abs(x - 500) < 85) { x = 500; y = 0; }
                    events.moved(atEdge ? x < 500 ? 0 : 1000 : x, y, atEdge);
                } else if (result == IslandGesture.Action.TAP) child.performClick();
                else if (result != IslandGesture.Action.NONE) events.gesture(result);
                moving = false;
            }
            case MotionEvent.ACTION_CANCEL -> {
                gesture.cancel();
                resetPull(true);
                child.setPressed(false);
                if (moving) resize();
                moving = false;
            }
            default -> { }
        }
        return true;
    }
}
