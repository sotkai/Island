package dev.sotkai.island;

/** Full-display pixel coordinates, independent of the inset coordinate system of an overlay. */
final class LensGeometry {
    final boolean active;
    final int centerX;
    final int centerY;
    final int gapPx;
    final int pillHeight;
    final int safeTop;
    final int maxWingPx;

    private final int safeLeft;
    private final int safeRight;
    private final int topPx;

    static final class Cutout {
        final int left;
        final int top;
        final int right;
        final int bottom;

        Cutout(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        int width() { return right - left; }
        int height() { return bottom - top; }
        int centerX() { return (left + right) / 2; }
        int centerY() { return (top + bottom) / 2; }
    }

    private LensGeometry(boolean active, int centerX, int centerY, int gapPx,
                        int pillHeight, int safeTop, int maxWingPx,
                        int safeLeft, int safeRight, int topPx) {
        this.active = active;
        this.centerX = centerX;
        this.centerY = centerY;
        this.gapPx = gapPx;
        this.pillHeight = pillHeight;
        this.safeTop = safeTop;
        this.maxWingPx = maxWingPx;
        this.safeLeft = safeLeft;
        this.safeRight = safeRight;
        this.topPx = topPx;
    }

    static LensGeometry compute(int width, int height, int safeLeft, int safeTop,
                               int safeRight, int statusHeight, Cutout cutout,
                               int mode, int offsetYdp, int gapDp,
                               float density, float scale) {
        int pillHeight = Math.max(Math.round(36 * scale * density),
                Math.min(statusHeight + Math.round(10 * density), Math.round(48 * density)));
        int middle = width / 2;
        int top = Math.max(safeTop, cutout == null ? 0 : cutout.bottom);
        LensGeometry fallback = new LensGeometry(false, middle, top, 0, pillHeight, top,
                Math.max(0, (safeRight - safeLeft) / 2), safeLeft, safeRight, top);
        if (height <= width || (mode != 1 && mode != 2) || density <= 0) return fallback;

        int cx = middle;
        int cy = (statusHeight > 0 ? statusHeight : Math.round(26 * density)) / 2;
        int gap = Math.round(Math.max(18, Math.min(60, gapDp)) * density);
        if (cutout == null) {
            if (mode != 2) return fallback;
        } else {
            int w = Math.round(cutout.width() / density);
            int h = Math.round(cutout.height() / density);
            // Some vendors report a rectangle reaching the very top, others the exact lens.
            if (w < 5 || w > 48 || h < 5 || h > 48
                    || Math.abs(cutout.centerX() - middle) > Math.round(12 * density)
                    || cutout.top < 0 || cutout.top > Math.max(statusHeight, Math.round(32 * density))
                    || cutout.bottom > Math.max(statusHeight, safeTop) + Math.round(30 * density)) {
                return fallback;
            }
            if (mode == 1) cx = cutout.centerX();
            if (cutout.top != 0) cy = cutout.centerY();
            // Also cover a slightly asymmetric sensor when manually aligned to screen center.
            int half = Math.max(cx - cutout.left, cutout.right - cx);
            gap = Math.max(gap, half * 2 + Math.round(6 * density));
        }
        gap += gap & 1;
        int offset = Math.max(-16, Math.min(16, offsetYdp));
        int shift = Integer.signum(offset) * Math.round(Math.abs(offset) * density);
        // Calibrate relative to the closest drawable position, not an offscreen ideal center.
        int pillTop = Math.max(0, Math.max(Math.round(2 * density), cy - pillHeight / 2) + shift);
        cy += shift;
        cy = Math.max(0, Math.min(height - 1, cy));

        int maxWing = Math.min(cx - safeLeft, safeRight - cx) - gap / 2;
        if (maxWing < Math.round(54 * density)) return fallback;
        int clearance = Math.max(top, cy + gap / 2) + Math.round(4 * density);
        return new LensGeometry(true, cx, cy, gap, pillHeight, clearance, maxWing, safeLeft, safeRight,
                Math.min(clearance, pillTop));
    }

    int centeredPillWidth(int singleWingWidthPx) {
        if (!active) return singleWingWidthPx;
        return Math.max(0, Math.min(singleWingWidthPx, maxWingPx)) * 2 + gapPx;
    }

    int anchorX(int pillWidth) {
        int x = centerX - pillWidth / 2;
        return Math.max(safeLeft, Math.min(safeRight - pillWidth, x));
    }

    int anchorY() { return topPx; }
}
