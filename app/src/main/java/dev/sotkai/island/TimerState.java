package dev.sotkai.island;

/** Immutable snapshot. A zero limit identifies the stopwatch. All times are milliseconds. */
final class TimerState {
    static final class Now {
        final long elapsedRealtime;
        final long currentTimeMillis;
        final int bootCount;

        Now(long elapsedRealtime, long currentTimeMillis, int bootCount) {
            this.elapsedRealtime = elapsedRealtime;
            this.currentTimeMillis = currentTimeMillis;
            this.bootCount = bootCount;
        }
    }

    final long limit;
    final long accrued;
    final boolean running;
    final long anchor;
    final long wall;
    final int boot;

    TimerState(long limit, long accrued, boolean running, long anchor, long wall, int boot) {
        this.limit = Math.max(0, limit);
        this.accrued = Math.max(0, accrued);
        this.running = running;
        this.anchor = anchor;
        this.wall = wall;
        this.boot = boot;
    }

    long activeMillis(Now now) {
        if (!running) return accrued;
        // elapsedRealtime includes sleep and ignores wall-clock edits. Its origin changes on boot.
        boolean restarted = boot != now.bootCount || now.elapsedRealtime < anchor;
        long delta = restarted ? Math.max(0, now.currentTimeMillis - wall)
                               : now.elapsedRealtime - anchor;
        return delta > Long.MAX_VALUE - accrued ? Long.MAX_VALUE : accrued + delta;
    }

    long remaining(Now now) {
        return Math.max(0, limit - activeMillis(now));
    }

    TimerState pause(Now now) {
        if (!running) return this;
        return new TimerState(limit, activeMillis(now), false, now.elapsedRealtime,
                now.currentTimeMillis, now.bootCount);
    }

    TimerState resume(Now now) {
        if (running || expired(now)) return this;
        return new TimerState(limit, accrued, true, now.elapsedRealtime,
                now.currentTimeMillis, now.bootCount);
    }

    static TimerState start(long limit, Now now) {
        return new TimerState(limit, 0, true, now.elapsedRealtime, now.currentTimeMillis, now.bootCount);
    }

    boolean expired(Now now) {
        return limit > 0 && activeMillis(now) >= limit;
    }
}
