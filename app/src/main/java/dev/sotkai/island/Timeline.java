package dev.sotkai.island;

import java.util.HashMap;
import java.util.Map;

/** Count only the active foreground interval. Clamp any session spanning midnight. */
final class Timeline {
    private final long midnight;
    private final Map<String, Long> spent = new HashMap<>();
    private String top;
    private long resumed;

    Timeline(long midnight) { this.midnight = midnight; }

    void enter(String pkg, long time) {
        if (pkg == null || pkg.equals(top)) return;
        leave(null, time);
        top = pkg;
        resumed = Math.max(time, midnight);
    }

    void leave(String pkg, long time) {
        if (top == null || (pkg != null && !pkg.equals(top))) return;
        if (time > resumed) spent.merge(top, time - resumed, Long::sum);
        top = null;
    }

    String current() { return top; }

    Map<String, Long> finish(long now) {
        leave(null, now);
        return spent;
    }
}
