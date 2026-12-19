package dev.sotkai.island;

import android.graphics.Rect;

/** A reveal lives entirely inside the final view. Coordinates are relative to that view. */
final class MorphFrame {
    private MorphFrame() {}

    /** Move the visible outline only as far as the stationary surface allows. */
    static int startOffset(Rect container, Rect expanded, Rect compact) {
        return Math.min(0, Math.max(container.top, compact.top) - expanded.top);
    }

    static Rect folded(Rect expanded, Rect compact) {
        if (expanded.isEmpty() || compact.isEmpty()) throw new IllegalArgumentException("Empty bounds");
        // Only the intersecting pixels should survive the fold. A camera pill above
        // the panel must not leave a second full-size capsule just below itself.
        int left = Look.clamp(compact.left - expanded.left, 0, expanded.width() - 1);
        int top = Look.clamp(compact.top - expanded.top, 0, expanded.height() - 1);
        int right = Look.clamp(compact.right - expanded.left, left + 1, expanded.width());
        int bottom = Look.clamp(compact.bottom - expanded.top, top + 1, expanded.height());
        return new Rect(left, top, right, bottom);
    }

    static void interpolate(Rect out, Rect start, int width, int height, float progress) {
        float t = Math.max(0f, Math.min(1f, progress));
        out.set(Math.round(start.left * (1f - t)), Math.round(start.top * (1f - t)),
                Math.round(IslandMotion.mix(start.right, width, t)),
                Math.round(IslandMotion.mix(start.bottom, height, t)));
    }
}
