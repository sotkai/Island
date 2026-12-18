package dev.sotkai.island;

import android.app.Application;

/** The application owns device state. Activities and the overlay subscribe for their visible lifetime. */
public final class IslandApp extends Application {
    Signals signals;

    @Override public void onCreate() {
        super.onCreate();
        signals = new Signals(this);
    }
}
