package dev.sotkai.island;

import java.util.LinkedHashMap;
import java.util.Map;

/** Keep just the percentage and notification key for active transfers. */
final class DownloadProgress {
    private static final int CAPACITY = 12;
    private final Map<String, Integer> active = new LinkedHashMap<>();

    int percent() {
        int latest = -1;
        for (int value : active.values()) latest = value;
        return latest;
    }

    /** A completion is meaningful only if the transfer was previously in progress. */
    boolean update(String key, int value, int max) {
        Integer old = active.remove(key);
        if (max <= 0 || value < 0) return false;
        if (value >= max) return old != null;
        if (active.size() == CAPACITY) active.remove(active.keySet().iterator().next());
        active.put(key, (int) (value * 100L / max));
        return false;
    }

    void remove(String key) { active.remove(key); }
    void clear() { active.clear(); }
}
