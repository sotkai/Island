package dev.sotkai.island;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;

/** A bounded application overlay. No full-screen input proxy or accessibility permission. */
@SuppressLint({"ViewConstructor", "RtlHardcoded"})
final class OverlaySurface extends FrameLayout {
    private final OverlayWindow owner;
    private final WindowManager windows;
    private final WindowManager.LayoutParams params;
    private final Rect applied = new Rect();
    private int appliedFlags;
    private boolean added;
    final Rect bounds = new Rect();
    final Rect content = new Rect();
    View child;
    boolean expanded, edge, dot, immersive;
    LensGeometry lens;

    OverlaySurface(Context context, OverlayWindow owner, WindowManager windows) {
        super(context);
        this.owner = owner;
        this.windows = windows;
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
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
        params.windowAnimations = 0;
        params.setTitle("Island");
        if (Build.VERSION.SDK_INT >= 30) {
            params.setFitInsetsTypes(0);
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        setOnApplyWindowInsetsListener((v, insets) -> {
            boolean next = Build.VERSION.SDK_INT >= 30 && !insets.isVisible(WindowInsets.Type.statusBars());
            if (immersive != next) {
                immersive = next;
                owner.insetsChanged(this);
            }
            return insets;
        });
    }

    boolean ready() { return added && getVisibility() == VISIBLE && child != null && child.isLaidOut(); }

    void bind(View view, Rect frame, Rect item, boolean big, boolean dock, boolean point,
              LensGeometry placement) {
        expanded = big;
        edge = dock;
        dot = point;
        lens = placement;
        bounds.set(frame);
        content.set(item);
        LayoutParams layout = new LayoutParams(item.width(), item.height(), Gravity.TOP | Gravity.LEFT);
        layout.leftMargin = item.left - frame.left;
        layout.topMargin = item.top - frame.top;
        if (view instanceof Shell shell)
            shell.fitOverlayShadow(Math.min(layout.leftMargin, frame.bottom - item.bottom));
        if (child != view) {
            removeAllViews();
            child = view;
            addView(view, layout);
        } else child.setLayoutParams(layout);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    boolean showSurface() { return showSurface(true); }

    boolean showSurface(boolean touchable) {
        setVisibility(VISIBLE);
        if (touchable) params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        return apply();
    }

    void hideSurface(boolean clear) {
        if (added && getVisibility() == VISIBLE) {
            setVisibility(INVISIBLE);
            params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            apply();
        }
        if (clear && child != null) {
            child.animate().cancel();
            removeAllViews();
            child = null;
        }
    }

    void moveTo(int x, int y) {
        content.offset(x - bounds.left, y - bounds.top);
        bounds.offsetTo(x, y);
        apply();
    }

    private boolean apply() {
        if (added && applied.equals(bounds) && params.flags == appliedFlags) return true;
        params.x = bounds.left;
        params.y = bounds.top;
        params.width = bounds.width();
        params.height = bounds.height();
        try {
            if (added) windows.updateViewLayout(this, params);
            else {
                windows.addView(this, params);
                added = true;
            }
            applied.set(bounds);
            appliedFlags = params.flags;
            return true;
        } catch (SecurityException | WindowManager.BadTokenException |
                 WindowManager.InvalidDisplayException | IllegalArgumentException denied) {
            owner.failed();
            return false;
        }
    }

    void release() {
        if (added) {
            try { windows.removeViewImmediate(this); } catch (IllegalArgumentException ignored) { }
            added = false;
        }
        removeAllViews();
        child = null;
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        owner.laidOut(this);
    }

    boolean dispatchContent(MotionEvent event) { return super.dispatchTouchEvent(event); }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        return owner.dispatch(this, event);
    }
}
