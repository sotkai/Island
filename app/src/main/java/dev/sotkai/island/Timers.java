package dev.sotkai.island;

import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Timers {
    static final String TIMER = "timer.", WATCH = "watch.", LAPS = "laps";
    private final Prefs p;
    private final int boot;

    Timers(Prefs prefs) {
        p = prefs;
        boot = Settings.Global.getInt(p.app.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    TimerState.Now now() {
        return new TimerState.Now(SystemClock.elapsedRealtime(), System.currentTimeMillis(), boot);
    }

    TimerState read(String key) {
        SharedPreferences d = p.data;
        if (!d.contains(key + "limit")) return null;
        return new TimerState(d.getLong(key + "limit", 0), d.getLong(key + "accrued", 0),
                d.getBoolean(key + "running", false), d.getLong(key + "anchor", 0),
                d.getLong(key + "wall", 0), d.getInt(key + "boot", -1));
    }

    void write(String key, TimerState state) {
        SharedPreferences.Editor e = p.data.edit();
        if (state == null) {
            for (String field : new String[]{"limit", "accrued", "running", "anchor", "wall", "boot"}) {
                e.remove(key + field);
            }
            if (WATCH.equals(key)) e.remove(LAPS);
        } else {
            e.putLong(key + "limit", state.limit).putLong(key + "accrued", state.accrued)
                    .putBoolean(key + "running", state.running).putLong(key + "anchor", state.anchor)
                    .putLong(key + "wall", state.wall).putInt(key + "boot", state.boot);
        }
        e.apply();
        if (TIMER.equals(key)) AlarmReceiver.scheduleTimer(p.app, state, now());
    }

    void toggle(String key) {
        TimerState state = read(key);
        if (state == null) return;
        TimerState.Now time = now();
        if (state.expired(time)) {
            finishIfDue();
        } else {
            write(key, state.running ? state.pause(time) : state.resume(time));
        }
    }

    void lap() {
        TimerState watch = read(WATCH);
        if (watch == null || !watch.running) return;
        List<String> entries = new ArrayList<>(laps());
        if (entries.size() >= 50) return;
        long elapsed = watch.activeMillis(now());
        entries.add(0, TimeText.display(elapsed, false) + String.format(java.util.Locale.ROOT,
                ".%02d", elapsed % 1000 / 10));
        p.set(LAPS, String.join(",", entries));
    }

    List<String> laps() {
        String s = p.value(LAPS);
        return s.isEmpty() ? Collections.emptyList() : java.util.Arrays.asList(s.split(","));
    }

    void rearm() {
        finishIfDue();
        TimerState timer = read(TIMER);
        if (timer != null && timer.running) AlarmReceiver.scheduleTimer(p.app, timer, now());
    }

    void restore() {
        TimerState.Now time = now();
        for (String key : new String[]{TIMER, WATCH}) {
            TimerState state = read(key);
            if (state != null && state.running && !state.expired(time)) {
                write(key, state.pause(time).resume(time));
            }
        }
        finishIfDue();
    }

    // The foreground tick and Android alarm both arrive on the main thread. Claim only once.
    void finishIfDue() {
        TimerState current = read(TIMER);
        if (current == null || !current.running || !current.expired(now())) return;
        write(TIMER, null);
        Alerts.remind(p, 1, "Таймер завершён", "Время вышло", Panel.TIMER);
    }
}
