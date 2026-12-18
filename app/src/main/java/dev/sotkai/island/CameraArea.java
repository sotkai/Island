package dev.sotkai.island;

import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;

/** Read full display metrics, since a small overlay can get empty or window-local insets. */
final class CameraArea {
    final int width;
    final int height;
    final int statusHeight;
    final Placement safe;
    final LensGeometry.Cutout cutout;
    final float density;

    private CameraArea(int width, int height, int statusHeight, Placement safe,
                       LensGeometry.Cutout cutout, float density) {
        this.width = width;
        this.height = height;
        this.statusHeight = statusHeight;
        this.safe = safe;
        this.cutout = cutout;
        this.density = density;
    }

    @SuppressWarnings("deprecation")
    static CameraArea read(Context context, WindowManager windows, View fullScreenView) {
        float density = context.getResources().getDisplayMetrics().density;

        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowMetrics metrics = windows.getMaximumWindowMetrics();
            return fromInsets(metrics.getBounds(), metrics.getWindowInsets(), density);
        }
        android.view.Display display = windows.getDefaultDisplay();
        android.graphics.Point size = new android.graphics.Point();
        display.getRealSize(size);
        int bar = Math.round(26 * density);
        int nav = Math.round(48 * density);
        int left = 0, top = bar, right = 0, bottom = nav;
        LensGeometry.Cutout cutout = null;
        if (Build.VERSION.SDK_INT >= 28) {
            WindowInsets root = fullScreenView == null ? null : fullScreenView.getRootWindowInsets();
            DisplayCutout spec = Build.VERSION.SDK_INT >= 29 ? display.getCutout()
                    : root == null ? null : root.getDisplayCutout();
            if (root != null) {
                top = Math.max(top, root.getStableInsetTop());
                left = root.getStableInsetLeft();
                right = root.getStableInsetRight();
                bottom = root.getStableInsetBottom();
            }
            if (spec != null) {
                cutout = extractCutout(spec);
                left = Math.max(left, spec.getSafeInsetLeft());
                top = Math.max(top, spec.getSafeInsetTop());
                right = Math.max(right, spec.getSafeInsetRight());
                bottom = Math.max(bottom, spec.getSafeInsetBottom());
            }
        }
        return new CameraArea(size.x, size.y, top,
                new Placement(left, top, size.x - right, size.y - bottom), cutout, density);
    }

    static CameraArea fromInsets(Rect bounds, WindowInsets insets, float density) {
        if (Build.VERSION.SDK_INT < 30) throw new UnsupportedOperationException("WindowMetrics");
        int width = bounds.width();
        int height = bounds.height();

        android.graphics.Insets systemBars = insets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars());
        android.graphics.Insets cutoutInsets = insets.getInsetsIgnoringVisibility(
                WindowInsets.Type.displayCutout());

        int safeLeft = Math.max(systemBars.left, cutoutInsets.left);
        int safeTop = Math.max(systemBars.top, cutoutInsets.top);
        int safeRight = width - Math.max(systemBars.right, cutoutInsets.right);
        int safeBottom = height - Math.max(systemBars.bottom, cutoutInsets.bottom);

        Placement safe = new Placement(safeLeft, safeTop, safeRight, safeBottom);
        int statusHeight = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top;

        DisplayCutout displayCutout = insets.getDisplayCutout();
        LensGeometry.Cutout cutout = extractCutout(displayCutout);

        return new CameraArea(width, height, statusHeight, safe, cutout, density);
    }

    private static LensGeometry.Cutout extractCutout(DisplayCutout displayCutout) {
        if (Build.VERSION.SDK_INT < 28 || displayCutout == null || displayCutout.getSafeInsetTop() == 0) return null;
        Rect topCutout = new Rect();
        if (Build.VERSION.SDK_INT >= 29) {
            topCutout.set(displayCutout.getBoundingRectTop());
        } else {
            for (Rect rect : displayCutout.getBoundingRects()) {
                if (rect.top < displayCutout.getSafeInsetTop()) topCutout.union(rect);
            }
        }
        if (topCutout.isEmpty()) return null;
        return new LensGeometry.Cutout(topCutout.left, topCutout.top,
                topCutout.right, topCutout.bottom);
    }

    LensGeometry lens(int mode, int offsetYdp, int gapDp, float scale) {
        return LensGeometry.compute(width, height, safe.left, safe.top, safe.right,
                statusHeight, cutout, mode, offsetYdp, gapDp, density, scale);
    }
}
