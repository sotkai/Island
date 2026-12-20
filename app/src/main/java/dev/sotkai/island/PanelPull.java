package dev.sotkai.island;

/** One finger, one axis. Distances are in screen pixels, independent of window insets. */
final class PanelPull {
    private final int slop;
    private final float density;
    private boolean possible, closing, captured;
    private float startX, startY, travel;
    private long start;

    PanelPull(int touchSlop, float density) {
        slop = touchSlop;
        this.density = density;
    }

    void begin(boolean close, float x, float y, long time) {
        possible = true;
        closing = close;
        captured = false;
        startX = x;
        startY = y;
        start = time;
        // The top row has little room to move before the screen edge.
        travel = close ? Math.max(30 * density, Math.min(y - slop, 72 * density)) : 168 * density;
    }

    boolean capture(float x, float y) {
        if (!possible || captured) return captured;
        float side = Math.abs(x - startX);
        float towards = distance(y);
        if (Math.max(side, Math.abs(towards)) <= slop) return false;
        if (towards <= 0 || side >= towards) possible = false;
        else if (towards > side * 1.35f) captured = true;
        return captured;
    }

    boolean captured() { return captured; }

    float progress(float y) {
        return Math.min(1f, Math.max(0f, (distance(y) - slop) / travel));
    }

    boolean commit(float y, long time) {
        float threshold = (closing ? 18 : 32) * density;
        if (time - start <= 180) threshold = 14 * density;
        return captured && distance(y) >= Math.max(1.5f * slop, threshold);
    }

    void cancel() { possible = captured = false; }

    private float distance(float y) { return closing ? startY - y : y - startY; }
}
