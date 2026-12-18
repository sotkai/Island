package dev.sotkai.island;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/** Exactly one small touchable window. The rest of the screen remains owned by the app below. */
// Constructed in code with live configuration, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class OverlayWindow extends FrameLayout {
    interface Events {
        void tapped();
        void outside();
        void moved(int x, int y, boolean atEdge);
        void touched(boolean down);
        void visibilityChanged();
        void failure();
    }

    private final Ui ui;
    private final Prefs p;
    private final WindowManager windows;
    private final WindowManager.LayoutParams params;
    private final Events events;
    private final int slop;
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
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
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
        if (child != null) child.setPressed(false);
    }

    void visible(boolean show) {
        if (!show) cancelGesture();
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
        int oldW = params.width, oldH = params.height;
        if (child != null) child.animate().cancel();
        removeAllViews();
        child = next;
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
        resize();
        if (motion && look.animate && oldW > 1 && getVisibility() == VISIBLE) {
            child.setPivotX(child.getMeasuredWidth() * p.number(Prefs.X, 500) / 1000f);
            child.setPivotY(child.getMeasuredHeight() * p.number(Prefs.Y, 0) / 1000f);
            child.setScaleX(lens != null ? 1 : Math.min(1.15f, Math.max(.32f, oldW / (float) params.width)));
            child.setScaleY(lens != null ? 1 : Math.min(1.12f, Math.max(.21f, oldH / (float) params.height)));
            child.setAlpha(.15f);
            child.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(look.duration).setInterpolator(new PathInterpolator(.22f, .95f, .3f, 1f)).start();
        }
    }

    void resize() {
        if (child == null) return;
        int limit = Math.max(1, safe.height() - margin * 2 - ui.dp(4));
        int width = expanded ? contentWidth() : docked ? ui.dp(16) : contentWidth();
        child.measure(MeasureSpec.makeMeasureSpec(width, expanded || docked ? MeasureSpec.EXACTLY :
                MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        LayoutParams layout = (LayoutParams) child.getLayoutParams();
        layout.width = child.getMeasuredWidth();
        layout.height = child.getMeasuredHeight();
        child.setLayoutParams(layout);
        params.width = child.getMeasuredWidth() + margin * 2;
        params.height = child.getMeasuredHeight() + margin * 2;
        if (lens != null) {
            params.x = lens.anchorX(params.width);
            params.y = lens.anchorY();
            params.height = lens.touchHeight(params.height, camera.statusHeight, ui.density, scale);
        } else {
            params.x = safe.x(p.number(Prefs.X, 500), params.width);
            params.y = safe.y(p.number(Prefs.Y, 0), params.height);
        }
        update();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (lens == null || systemAdjusted || !attached || moving || holding || !isShown()) return;
        getLocationOnScreen(location);
        if (Math.abs(location[0] - params.x) > ui.dp(3)
                || Math.abs(location[1] - params.y) > ui.dp(5)) {
            // Some OEMs force all third-party overlays out of the system bar.
            systemAdjusted = true;
            post(events::visibilityChanged);
        }
    }

    private void update() {
        try {
            if (attached) windows.updateViewLayout(this, params);
            else {
                windows.addView(this, params);
                attached = true;
            }
        } catch (SecurityException | WindowManager.BadTokenException |
                 WindowManager.InvalidDisplayException | IllegalArgumentException denied) {
            events.failure();
        }
    }

    void remove() {
        cancelGesture();
        if (child != null) child.animate().cancel();
        if (attached) {
            try { windows.removeViewImmediate(this); } catch (IllegalArgumentException ignored) { }
            attached = false;
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (getVisibility() != VISIBLE) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_OUTSIDE) {
            events.outside();
            return false;
        }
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
                startX = params.x;
                startY = params.y;
                downX = event.getRawX();
                downY = event.getRawY();
                moving = false;
                child.setPressed(true);
            }
            case MotionEvent.ACTION_MOVE -> {
                float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                if (!p.has(Prefs.LOCKED) && Math.hypot(dx, dy) > slop) moving = true;
                if (moving) {
                    params.x = Look.clamp(startX + Math.round(dx), safe.left, safe.right - params.width);
                    params.y = Look.clamp(startY + Math.round(dy), safe.top, safe.bottom - params.height);
                    update();
                }
            }
            case MotionEvent.ACTION_UP -> {
                child.setPressed(false);
                if (moving) {
                    boolean atEdge = params.x <= safe.left + ui.dp(2)
                            || params.x + params.width >= safe.right - ui.dp(2);
                    int x = safe.saveX(params.x, params.width);
                    int y = safe.saveY(params.y, params.height);
                    if (!atEdge && y < 15 && Math.abs(x - 500) < 85) { x = 500; y = 0; }
                    events.moved(atEdge ? x < 500 ? 0 : 1000 : x, y, atEdge);
                } else child.performClick();
                moving = false;
            }
            case MotionEvent.ACTION_CANCEL -> {
                child.setPressed(false);
                if (moving) resize();
                moving = false;
            }
            default -> { }
        }
        return true;
    }
}
