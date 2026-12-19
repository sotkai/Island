package dev.sotkai.island;

final class IdleCamera {
    private static final long COLLAPSE_DELAY_MS = 4000;

    private long deadline = Long.MAX_VALUE;
    private boolean collapsed;

    /** Monotonic deadline. Unrelated changes such as a battery update do not wake the pill. */
    long update(long now, boolean eligible, boolean contentChanged) {
        if (!eligible) {
            deadline = Long.MAX_VALUE;
            collapsed = false;
        } else {
            if (contentChanged || deadline == Long.MAX_VALUE) wake(now);
            if (now >= deadline) collapsed = true;
        }
        return collapsed ? Long.MAX_VALUE : deadline;
    }

    boolean collapsed() { return collapsed; }

    void wake(long now) {
        collapsed = false;
        deadline = now + COLLAPSE_DELAY_MS;
    }

    void collapse() {
        deadline = 0;
        collapsed = true;
    }

    // The system may describe the punch hole with a rectangle extending to the screen edge.
    static int diameter(LensGeometry lens, float density) {
        return Math.min(lens.gapPx, Math.max(Math.round(18 * density),
                Math.max(lens.sensorSpan, Math.min(Math.round(23 * density), lens.gapPx - Math.round(8 * density)))));
    }
}
