package dev.sotkai.island;

import android.app.Application;

/** The application owns device state. Activities and the overlay subscribe for their visible lifetime. */
public final class IslandApp extends Application {
    Signals signals;
    GlobalBars bars;

    static GlobalBars bars(android.content.Context c) {
        return ((IslandApp) c.getApplicationContext()).bars;
    }

    @Override public void onCreate() {
        super.onCreate();
        signals = new Signals(this);
        bars = new GlobalBars(this, signals.prefs);
    }
}
