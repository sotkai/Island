package dev.sotkai.island;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Collections;
import java.util.Set;

final class Prefs {
    static final String ON = "enabled", BOOT = "boot", MUSIC = "music", MESSAGES = "messages",
            POWER = "power", HEADPHONES = "headphones", HIDE_FULLSCREEN = "hideFullscreen",
            ECONOMY = "economy", LOCKED = "locked", SHOW_BATTERY = "battery", PREVIEWS = "previews",
            VISUAL = "effect", BORDER = "border", SHADOW = "shadow", THEME = "theme",
            PHOTO = "photo", RADIUS = "radius", SCALE = "scale", OPACITY = "opacity", FONT = "font",
            ACCENT = "accent", BASE = "base", X = "x", Y = "y", EDGE = "edge", HINT = "greeting",
            FAVOURITES = "favourites", MUTED = "muted", SPEED = "speed", TABS = "tabs",
            DOWNLOADS = "downloads", AUTO_COLLAPSE = "collapse", SOUND = "sound",
            HIDE_APPS = "hideApps", HIDE_GAMES = "hideGames", NOTES = "notes",
            LEFT = "sideLeft", SHOW_CLOCK = "showClock", PROGRESS = "progress";
    static final String GLOBAL_BAR = "globalBars";
    static final String MOTION = "motion", ART_TINT = "artTint", GESTURES = "gestures",
            CAMERA_IDLE = "cameraIdle", ROUTE = "route";
    static final String HIDE_STATUS_BAR = "hideStatusBar", LENS = "lensMode",
            LENS_Y = "lensOffsetY", LENS_GAP = "lensGap";
    static final String HOME_WIDGETS = "homeWidgets", HOME_VISIBLE = "homeVisible";
    final SharedPreferences data;
    final Context app;

    Prefs(Context context) {
        app = context.getApplicationContext();
        data = app.getSharedPreferences("island", Context.MODE_PRIVATE);
    }

    boolean has(String key) {
        boolean defaultOn = switch (key) {
            case GESTURES, ART_TINT, HIDE_STATUS_BAR, POWER, HEADPHONES, MUSIC, SHADOW,
                    SHOW_BATTERY, AUTO_COLLAPSE, SOUND, SHOW_CLOCK, PROGRESS -> true;
            default -> false;
        };
        return data.getBoolean(key, defaultOn);
    }

    int number(String key, int fallback) { return data.getInt(key, fallback); }

    String value(String key) { return data.getString(key, ""); }

    Set<String> list(String key) { return data.getStringSet(key, Collections.emptySet()); }

    void set(String key, boolean value) { data.edit().putBoolean(key, value).apply(); }

    void set(String key, int value) { data.edit().putInt(key, value).apply(); }

    void set(String key, String value) { data.edit().putString(key, value).apply(); }

    void position(int x, int y, boolean docked) {
        data.edit().putInt(X, x).putInt(Y, y).putBoolean(EDGE, docked)
                .putBoolean(LEFT, x < 500).apply();
    }

    // A centered fallback on the S26 Ultra also works when One UI withholds cutout bounds.
    static int defaultLensMode() {
        return LensGeometry.defaultMode(Build.MANUFACTURER, Build.MODEL);
    }

    int lensMode() {
        return Look.clamp(number(LENS, defaultLensMode()), 0, 2);
    }

    void calibrate(int mode, int offsetDp, int gapDp) {
        SharedPreferences.Editor edit = data.edit().putInt(LENS, Look.clamp(mode, 0, 2))
                .putInt(LENS_Y, Look.clamp(offsetDp, -16, 16))
                .putInt(LENS_GAP, Look.clamp(gapDp, 18, 60));
        if (mode != 0) edit.putInt(X, 500).putInt(Y, 0).putBoolean(EDGE, false).putBoolean(LEFT, false);
        edit.apply();
    }

    boolean centered() {
        return !has(EDGE) && number(X, 500) == 500 && number(Y, 0) == 0;
    }

    void resetAppearance() {
        SharedPreferences.Editor editor = data.edit();
        for (String key : new String[] {VISUAL, BORDER, SHADOW, THEME, PHOTO, RADIUS, SCALE,
                OPACITY, FONT, ACCENT, BASE, HINT, SPEED, TABS, PROGRESS, SHOW_CLOCK, SHOW_BATTERY,
                HOME_WIDGETS, HOME_VISIBLE, MOTION, ART_TINT}) {
            editor.remove(key);
        }
        editor.apply();
    }

    void useTheme(int theme) {
        data.edit().putInt(THEME, theme).remove(ACCENT).remove(BASE).remove(PHOTO).apply();
    }
}
